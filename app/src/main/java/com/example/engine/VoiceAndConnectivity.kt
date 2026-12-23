package com.example.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.speech.tts.TextToSpeech
import com.example.R
import com.example.model.AppLanguage
import com.example.model.HazardType
import com.example.model.VoiceOption
import com.example.model.VoiceStylePreset
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

enum class VoiceEngineMode {
    OFFLINE_GPS_ARABIC_TTS
}

enum class AlertSoundProfile {
    /** Exact single-shot radar beep clip from user video ONLY for Speed Enforcement Radar (Saher). */
    SPEED_CAMERA_RADAR,

    /** Urgent dual-pulse emergency alarm for Crash. */
    CRASH_ALERT,

    /** Smooth descending double tone for Slowdown / Traffic. */
    SLOWDOWN_TRAFFIC,

    /** Rhythmic double work-zone caution knock for Construction. */
    CONSTRUCTION_WORK,

    /** Three-step caution cadence for Lane Closure. */
    LANE_CLOSURE_WARN,

    /** Clean dual recalculation chime when rerouting off-course. */
    REROUTE_CHIME
}

internal data class PcmClip(
    val samples: ShortArray,
    val sampleRate: Int
)

/**
 * 100% Pure Offline GPS Multi-Voice Guidance + Exact One-Shot Radar Beep & Road Alert Chime Engine.
 *
 * - Zero AI, Zero API Keys, Zero Internet Required.
 * - Discovers all installed offline Arabic & English `TextToSpeech` voices plus curated style presets
 *   (Clear, Deep, Fast, Calm).
 * - Speed Radar (`HazardType.SPEED_CAMERA`) plays the exact extracted rapid-beep WAV (`R.raw.radar_alert_beep`)
 *   STRICTLY ONCE (never looped) with ZERO voice narration so the driver immediately focuses on speed/seatbelt.
 * - Other hazards (Crash, Slowdown, Construction, Lane Closure) play their own distinct chimes + voice guidance.
 */
class VoiceGuidanceEngine(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var currentChimeJob: Job? = null
    private var currentSpeechJob: Job? = null
    private val speechGeneration = java.util.concurrent.atomic.AtomicLong(0L)
    private var activeAudioFocusRequest: AudioFocusRequest? = null

    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var lastSpokenKey: String? = null
    private var lastAlertKey: String? = null

    @Volatile
    private var selectedVoiceId: String = ""

    @Volatile
    private var voiceStylePreset: VoiceStylePreset = VoiceStylePreset.GOOGLE_ARABIC_MALE

    @Volatile
    private var cachedRadarClip: PcmClip? = null

    @Volatile
    private var cachedSystemVoices: List<android.speech.tts.Voice> = emptyList()

    private val _lastUsedMode = MutableStateFlow(VoiceEngineMode.OFFLINE_GPS_ARABIC_TTS)
    val lastUsedMode: StateFlow<VoiceEngineMode> = _lastUsedMode.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<VoiceOption>> = _availableVoices.asStateFlow()

    init {
        scope.launch {
            runCatching {
                val hasGoogleTts = runCatching {
                    appContext.packageManager.getPackageInfo("com.google.android.tts", 0) != null
                }.getOrDefault(false)
                val initListener = TextToSpeech.OnInitListener { status ->
                    isTtsReady = status == TextToSpeech.SUCCESS
                    if (isTtsReady) {
                        refreshAvailableVoices()
                    }
                }
                tts = if (hasGoogleTts) {
                    TextToSpeech(appContext, initListener, "com.google.android.tts")
                } else {
                    TextToSpeech(appContext, initListener)
                }
            }
        }
    }

    fun configureVoice(voiceId: String, stylePreset: VoiceStylePreset) {
        selectedVoiceId = voiceId
        voiceStylePreset = stylePreset
    }

    fun refreshAvailableVoices() {
        val engine = tts ?: return
        scope.launch {
            val voices = runCatching { engine.voices }.getOrNull().orEmpty().toList()
            if (voices.isEmpty()) return@launch
            cachedSystemVoices = voices

            val filtered = voices
                .filter { voice ->
                    val lang = voice.locale?.language?.lowercase(Locale.ROOT)
                    lang == "ar" || lang == "en"
                }
                .sortedWith(
                    compareBy<android.speech.tts.Voice>(
                        { it.isNetworkConnectionRequired },
                        { if (it.locale?.language?.lowercase(Locale.ROOT) == "ar") 0 else 1 },
                        { it.locale?.country != "SA" && it.locale?.country != "US" },
                        { it.name }
                    )
                )
                .distinctBy { it.name }
                .take(16)
                .mapIndexed { idx, voice ->
                    val loc = voice.locale ?: Locale.US
                    val isAr = loc.language.equals("ar", ignoreCase = true)
                    val regionLabel = loc.getDisplayCountry(Locale.ENGLISH).takeIf { it.isNotBlank() }
                        ?: loc.country.ifBlank { if (isAr) "Arabic" else "English" }
                    val nameLower = voice.name.lowercase(Locale.ROOT)
                    val tagSuffix = voice.name
                        .substringAfterLast('-')
                        .substringAfterLast('_')
                        .uppercase(Locale.ROOT)
                        .take(6)
                    val isFemale = isFemaleVoiceName(nameLower)
                    val label = when {
                        isAr && nameLower.contains("x-ard") -> "خرائط جوجل (رجل 1 • $regionLabel)"
                        isAr && nameLower.contains("x-are") -> "خرائط جوجل (رجل 2 • $regionLabel)"
                        isAr && isArabicMaleVoiceName(nameLower) -> "العربية (رجل • $regionLabel)"
                        isAr && isFemale -> "العربية (أنثى • $regionLabel)"
                        isAr -> "العربية ($regionLabel) ${idx + 1}"
                        !isAr && isEnglishMaleVoiceName(nameLower) -> "English (Male • $regionLabel) $tagSuffix"
                        !isAr && isFemale -> "English (Female • $regionLabel) $tagSuffix"
                        else -> "English ($regionLabel) $tagSuffix"
                    }
                    VoiceOption(
                        id = voice.name,
                        displayName = label.trim(),
                        localeTag = loc.toLanguageTag(),
                        isArabic = isAr
                    )
                }
            _availableVoices.value = filtered
        }
    }

    fun soundProfileFor(type: HazardType): AlertSoundProfile = when (type) {
        HazardType.SPEED_CAMERA -> AlertSoundProfile.SPEED_CAMERA_RADAR
        HazardType.CRASH -> AlertSoundProfile.CRASH_ALERT
        HazardType.SLOWDOWN -> AlertSoundProfile.SLOWDOWN_TRAFFIC
        HazardType.CONSTRUCTION -> AlertSoundProfile.CONSTRUCTION_WORK
        HazardType.LANE_CLOSURE -> AlertSoundProfile.LANE_CLOSURE_WARN
    }

    /**
     * Speed cameras / radars MUST play ONLY the sharp one-shot radar beep with ZERO voice narration.
     * Other hazards (crash, slowdown, construction, lane closure) still allow voice guidance.
     */
    fun shouldSpeakForHazard(type: HazardType): Boolean = type != HazardType.SPEED_CAMERA

    fun speak(
        message: String,
        language: AppLanguage,
        isOnline: Boolean = true,
        dedupeKey: String? = null,
        onStatus: ((VoiceEngineMode, String?) -> Unit)? = null
    ) {
        val cleanMessage = message.trim()
        if (cleanMessage.isBlank()) return
        if (dedupeKey != null && dedupeKey == lastSpokenKey) return
        lastSpokenKey = dedupeKey

        _lastUsedMode.value = VoiceEngineMode.OFFLINE_GPS_ARABIC_TTS
        speakWithDeviceTts(cleanMessage, language, isOnline, dedupeKey)
        onStatus?.invoke(VoiceEngineMode.OFFLINE_GPS_ARABIC_TTS, null)
    }

    /**
     * Plays the exact alert sound for a road hazard:
     * - SPEED_CAMERA: Plays the extracted one-shot radar beep (`R.raw.radar_alert_beep`) ONCE,
     *   never looped, and NEVER speaks voice narration.
     * - CRASH / SLOWDOWN / CONSTRUCTION / LANE_CLOSURE: Plays distinct synthesized chime + optional voice.
     */
    fun playHazardAlert(
        type: HazardType,
        distanceMeters: Double?,
        language: AppLanguage,
        speakVoice: Boolean = true,
        dedupeKey: String? = null
    ) {
        if (dedupeKey != null && dedupeKey == lastAlertKey) return
        lastAlertKey = dedupeKey

        val profile = soundProfileFor(type)
        playChime(profile)

        if (speakVoice && shouldSpeakForHazard(type)) {
            val announcement = buildAlertAnnouncement(type, distanceMeters, language)
            val gen = speechGeneration.incrementAndGet()
            currentSpeechJob?.cancel()
            currentSpeechJob = scope.launch {
                delay(420L)
                if (speechGeneration.get() != gen) return@launch
                // Always prefer instant local Google Maps Male voice so hazard alerts never fall back to a female default!
                speakWithDeviceTts(announcement, language, isOnline = false, dedupeKey = dedupeKey ?: "alert_${type.id}", expectedGen = gen)
            }
        }
    }

    fun playChime(profile: AlertSoundProfile) {
        currentChimeJob?.cancel()
        currentChimeJob = scope.launch {
            runCatching {
                requestTransientAudioFocus()
                val clip = if (profile == AlertSoundProfile.SPEED_CAMERA_RADAR) {
                    loadRadarWavClip() ?: PcmClip(synthesizeChimePcm(profile, 22_050), 22_050)
                } else {
                    PcmClip(synthesizeChimePcm(profile, 22_050), 22_050)
                }
                val pcm = clip.samples
                val sampleRate = clip.sampleRate
                if (pcm.isEmpty()) return@launch

                val minBuf = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(pcm.size * 2)

                // MODE_STATIC plays the buffer strictly ONCE and stops — guaranteed non-looping.
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                try {
                    track.setVolume(AudioTrack.getMaxVolume())
                    track.write(pcm, 0, pcm.size)
                    track.play()
                    val durationMs = (pcm.size * 1000L) / sampleRate + 60L
                    delay(durationMs)
                } finally {
                    runCatching { track.stop() }
                    runCatching { track.release() }
                }
            }
        }
    }

    /**
     * Loads the exact extracted single-shot radar beep clip from `R.raw.radar_alert_beep`
     * (mono 16-bit PCM WAV), applies balanced loudness normalization + soft limiting so it is
     * clearly audible over road/AC noise without clipping, and caches it in memory.
     */
    internal fun loadRadarWavClip(): PcmClip? {
        cachedRadarClip?.let { return it }
        return runCatching {
            val bytes = appContext.resources.openRawResource(R.raw.radar_alert_beep).use { it.readBytes() }
            val parsed = parseMono16BitWav(bytes)
            if (parsed != null) {
                val boosted = PcmClip(
                    samples = normalizeAndBoostPcm(parsed.samples, targetPeak = 0.92, gainBoost = 2.25),
                    sampleRate = parsed.sampleRate
                )
                cachedRadarClip = boosted
                boosted
            } else {
                null
            }
        }.getOrNull()
    }

    /**
     * Generates 5 distinct 16-bit PCM tone signatures (SPEED_CAMERA_RADAR acts as fallback if WAV unavailable):
     * - SPEED_CAMERA_RADAR: Rapid urgent radar beep sequence
     * - CRASH_ALERT: Urgent dual-pulse emergency alarm (440Hz -> 587Hz -> 440Hz -> 587Hz)
     * - SLOWDOWN_TRAFFIC: Smooth descending congestion caution (740Hz -> 587Hz)
     * - CONSTRUCTION_WORK: Rhythmic double work-zone knock (880Hz -> 880Hz)
     * - LANE_CLOSURE_WARN: Three-step lane merge caution cadence (784Hz -> 659Hz -> 523Hz)
     */
    internal fun synthesizeChimePcm(profile: AlertSoundProfile, sampleRate: Int = 22_050): ShortArray {
        val segments: List<Triple<Double, Int, Double>> = when (profile) {
            AlertSoundProfile.SPEED_CAMERA_RADAR -> listOf(
                Triple(2093.0, 58, 0.62),
                Triple(0.0, 28, 0.0),
                Triple(2093.0, 58, 0.62),
                Triple(0.0, 28, 0.0),
                Triple(2349.0, 68, 0.65),
                Triple(0.0, 28, 0.0),
                Triple(2349.0, 72, 0.65)
            )
            AlertSoundProfile.CRASH_ALERT -> listOf(
                Triple(440.0, 110, 0.60),
                Triple(0.0, 35, 0.0),
                Triple(587.33, 120, 0.62),
                Triple(0.0, 45, 0.0),
                Triple(440.0, 110, 0.58),
                Triple(0.0, 35, 0.0),
                Triple(587.33, 140, 0.60)
            )
            AlertSoundProfile.SLOWDOWN_TRAFFIC -> listOf(
                Triple(740.0, 140, 0.50),
                Triple(0.0, 50, 0.0),
                Triple(587.33, 200, 0.48)
            )
            AlertSoundProfile.CONSTRUCTION_WORK -> listOf(
                Triple(880.0, 100, 0.52),
                Triple(0.0, 65, 0.0),
                Triple(880.0, 130, 0.52)
            )
            AlertSoundProfile.LANE_CLOSURE_WARN -> listOf(
                Triple(783.99, 95, 0.52),
                Triple(0.0, 40, 0.0),
                Triple(659.25, 95, 0.50),
                Triple(0.0, 40, 0.0),
                Triple(523.25, 160, 0.48)
            )
            AlertSoundProfile.REROUTE_CHIME -> listOf(
                Triple(587.33, 85, 0.50),
                Triple(0.0, 35, 0.0),
                Triple(783.99, 120, 0.54)
            )
        }

        val totalSamples = segments.sumOf { (sampleRate * it.second) / 1000 }
        val buffer = ShortArray(totalSamples)
        var offset = 0
        for ((freqHz, durationMs, amp) in segments) {
            val count = (sampleRate * durationMs) / 1000
            val fadeSamples = (count * 0.16).toInt().coerceAtLeast(1)
            for (i in 0 until count) {
                if (offset + i >= buffer.size) break
                if (freqHz <= 0.0) {
                    buffer[offset + i] = 0
                } else {
                    val env = when {
                        i < fadeSamples -> i.toDouble() / fadeSamples
                        i > count - fadeSamples -> (count - i).toDouble() / fadeSamples
                        else -> 1.0
                    }.coerceIn(0.0, 1.0)
                    val angle = 2.0 * PI * freqHz * i / sampleRate
                    val wave = sin(angle) + 0.18 * sin(angle * 2.0)
                    val sample = (wave * amp * env * 24000.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    buffer[offset + i] = sample.toShort()
                }
            }
            offset += count
        }
        return buffer
    }

    internal fun buildAlertAnnouncement(
        type: HazardType,
        distanceMeters: Double?,
        language: AppLanguage
    ): String {
        val distTextAr = distanceMeters?.let { meters ->
            val safe = meters.coerceAtLeast(10.0)
            when {
                safe < 100.0 -> "على بُعد ${Math.round(safe)} متراً، "
                safe < 1000.0 -> "على بُعد ${Math.round(safe / 10.0) * 10} متراً، "
                else -> "على بُعد ${String.format(Locale.US, "%.1f", safe / 1000.0)} كيلومتر، "
            }
        } ?: ""
        val distTextEn = distanceMeters?.let { meters ->
            val safe = meters.coerceAtLeast(10.0)
            when {
                safe < 100.0 -> "${Math.round(safe)} meters ahead, "
                safe < 1000.0 -> "${Math.round(safe / 10.0) * 10} meters ahead, "
                else -> "${String.format(Locale.US, "%.1f", safe / 1000.0)} kilometers ahead, "
            }
        } ?: ""

        return if (language == AppLanguage.ARABIC) {
            when (type) {
                HazardType.SPEED_CAMERA -> ""
                HazardType.CRASH -> "${distTextAr}تنبيه، حادث مروري أمامك، يرجى الحذر"
                HazardType.SLOWDOWN -> "${distTextAr}تنبيه، تباطؤ وازدحام مروري أمامك"
                HazardType.CONSTRUCTION -> "${distTextAr}تنبيه، أعمال طرق أمامك"
                HazardType.LANE_CLOSURE -> "${distTextAr}تنبيه، مسار مغلق أمامك"
            }
        } else {
            when (type) {
                HazardType.SPEED_CAMERA -> ""
                HazardType.CRASH -> "${distTextEn}crash reported ahead. Drive carefully."
                HazardType.SLOWDOWN -> "${distTextEn}traffic slowdown ahead."
                HazardType.CONSTRUCTION -> "${distTextEn}road construction ahead."
                HazardType.LANE_CLOSURE -> "${distTextEn}lane closure ahead."
            }
        }
    }

    fun speakTestSample(
        language: AppLanguage,
        @Suppress("UNUSED_PARAMETER") isOnline: Boolean = false,
        onStatus: ((VoiceEngineMode, String?) -> Unit)? = null
    ) {
        resetDedupe()
        val sample = if (language == AppLanguage.ARABIC) {
            "مرحباً بك في خرائط السعودية. بعد مئتي متر، انعطف يميناً نحو طريق الملك فهد."
        } else {
            "Welcome to Saudi GPS. In two hundred meters, turn right onto King Fahd Road."
        }
        speak(
            message = sample,
            language = language,
            isOnline = isOnline,
            dedupeKey = "voice_test_${System.currentTimeMillis()}",
            onStatus = onStatus
        )
    }

    private fun requestTransientAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .build()
                activeAudioFocusRequest = req
                am.requestAudioFocus(req)
            }
        }
    }

    private fun abandonTransientAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                activeAudioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                activeAudioFocusRequest = null
            }
        }
    }

    /**
     * Immediately silences any active or queued TTS narration and alert chimes (mid-sentence stop!).
     * Must be called whenever the user stops/closes navigation or mutes voice guidance.
     */
    fun stopSpeaking() {
        speechGeneration.incrementAndGet()
        currentSpeechJob?.cancel()
        currentSpeechJob = null
        currentChimeJob?.cancel()
        currentChimeJob = null
        lastSpokenKey = null
        lastAlertKey = null
        runCatching { tts?.stop() }
        abandonTransientAudioFocus()
    }

    internal fun currentSpeechGenerationForTest(): Long = speechGeneration.get()

    private fun speakWithDeviceTts(
        message: String,
        language: AppLanguage,
        isOnline: Boolean,
        dedupeKey: String?,
        expectedGen: Long? = null
    ) {
        if (!isTtsReady || message.isBlank()) return
        val myGen = expectedGen ?: speechGeneration.incrementAndGet()
        val runBlock: suspend CoroutineScope.() -> Unit = {
            runCatching {
                if (speechGeneration.get() != myGen) return@runCatching
                requestTransientAudioFocus()
                val engine = tts ?: return@runCatching
                val style = voiceStylePreset
                val targetVoiceId = selectedVoiceId
                val allVoices = cachedSystemVoices.ifEmpty {
                    runCatching { engine.voices }.getOrNull().orEmpty().toList().also {
                        if (it.isNotEmpty()) cachedSystemVoices = it
                    }
                }
                if (speechGeneration.get() != myGen) return@runCatching

                val chosenVoice = when {
                    targetVoiceId.isNotBlank() -> allVoices.firstOrNull { it.name == targetVoiceId }
                    style == VoiceStylePreset.GOOGLE_ARABIC_MALE || style == VoiceStylePreset.DEEP_MALE -> {
                        val langCode = if (language == AppLanguage.ARABIC) "ar" else "en"
                        val langVoices = allVoices.filter { v ->
                            v.locale?.language.equals(langCode, ignoreCase = true) &&
                                v.features?.none { it.equals("female", ignoreCase = true) } != false
                        }
                        val bestName = selectBestMaleVoiceName(
                            candidates = langVoices.map { it.name to it.isNetworkConnectionRequired },
                            language = language,
                            isOnline = isOnline
                        )
                        if (bestName != null) langVoices.firstOrNull { it.name == bestName } else null
                    }
                    else -> null
                }

                if (speechGeneration.get() != myGen) return@runCatching
                if (chosenVoice != null) {
                    engine.voice = chosenVoice
                } else {
                    val locale = if (language == AppLanguage.ARABIC) Locale("ar", "SA") else Locale.US
                    val res = engine.setLanguage(locale)
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        engine.setLanguage(if (language == AppLanguage.ARABIC) Locale("ar") else Locale.US)
                    }
                }
                // ALWAYS use natural 1.0 pitch for Google Arabic Male — NEVER pitch-shift downward into robotic/distorted audio!
                val effectivePitch = if (style == VoiceStylePreset.GOOGLE_ARABIC_MALE) 1.0f else style.pitch
                engine.setSpeechRate(style.rate)
                engine.setPitch(effectivePitch)
                if (speechGeneration.get() != myGen) return@runCatching
                engine.speak(message, TextToSpeech.QUEUE_FLUSH, null, dedupeKey ?: "nav_step")
            }
        }
        if (expectedGen != null) {
            scope.launch(block = runBlock)
        } else {
            currentSpeechJob?.cancel()
            currentSpeechJob = scope.launch(block = runBlock)
        }
    }

    fun resetDedupe() {
        lastSpokenKey = null
        lastAlertKey = null
    }

    fun shutdown() {
        stopSpeaking()
        scope.cancel()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        isTtsReady = false
    }

    companion object {
        /**
         * Google Speech Services (`com.google.android.tts`) female voice identifiers.
         * NOTE: `ar-xa-x-arc` and `ar-xa-x-arz` are FEMALE in Google TTS!
         */
        internal fun isFemaleVoiceName(nameLower: String): Boolean =
            nameLower.contains("x-arc") ||
                nameLower.contains("x-arz") ||
                nameLower.contains("en-us-x-sfg") ||
                nameLower.contains("en-us-x-iob") ||
                nameLower.contains("en-us-x-iog") ||
                nameLower.contains("en-us-x-tpc") ||
                nameLower.contains("en-us-x-tpf") ||
                nameLower.contains("female") ||
                nameLower.contains("-f-") ||
                nameLower.contains("laila") ||
                nameLower.contains("mariam") ||
                nameLower.contains("zeina") ||
                nameLower.contains("salma") ||
                nameLower.contains("hoda") ||
                nameLower.contains("amira") ||
                nameLower.contains("fatima") ||
                nameLower.contains("nora") ||
                nameLower.contains("sara") ||
                nameLower.contains("zaynab")

        /**
         * Google Speech Services authentic Arabic MALE voices:
         * `ar-xa-x-ard` (Classic Google Maps Male #1) and `ar-xa-x-are` (Deep Google Male #2).
         */
        internal fun isArabicMaleVoiceName(nameLower: String): Boolean {
            if (isFemaleVoiceName(nameLower)) return false
            return nameLower.contains("x-ard") ||
                nameLower.contains("x-are") ||
                nameLower.contains("x-arm") ||
                nameLower.contains("x-arb") ||
                nameLower.contains("hamed") ||
                nameLower.contains("maged") ||
                nameLower.contains("tarik") ||
                nameLower.contains("naayf") ||
                nameLower.contains("male") ||
                nameLower.contains("-m-")
        }

        internal fun isEnglishMaleVoiceName(nameLower: String): Boolean {
            if (isFemaleVoiceName(nameLower)) return false
            return nameLower.contains("en-us-x-iom") ||
                nameLower.contains("en-us-x-iol") ||
                nameLower.contains("en-us-x-tpd") ||
                nameLower.contains("en-gb-x-rjs") ||
                nameLower.contains("en-gb-x-gbb") ||
                nameLower.contains("en-gb-x-gbd") ||
                nameLower.contains("male") ||
                nameLower.contains("-m-")
        }

        /**
         * Pure testable voice selector guaranteeing authentic Google Maps Male voices are ALWAYS
         * chosen ahead of female voices (`ar-xa-x-arc` / `ar-xa-x-arz`), preferring zero-latency
         * local variants first so crash alerts and offline turns never fall back to a woman's voice.
         */
        internal fun selectBestMaleVoiceName(
            candidates: List<Pair<String, Boolean>>,
            language: AppLanguage,
            isOnline: Boolean
        ): String? {
            if (candidates.isEmpty()) return null
            val ranked: List<Pair<String, Int>> = candidates.mapNotNull { (name, netReq) ->
                if (netReq && !isOnline) return@mapNotNull null
                val lower = name.lowercase(Locale.ROOT)
                if (isFemaleVoiceName(lower)) return@mapNotNull null
                val score = if (language == AppLanguage.ARABIC) {
                    when {
                        lower.contains("x-ard") -> 100
                        lower.contains("x-are") -> 90
                        lower.contains("x-arm") -> 75
                        lower.contains("x-arb") -> 70
                        lower.contains("hamed") || lower.contains("maged") || lower.contains("tarik") || lower.contains("naayf") -> 65
                        lower.contains("male") || lower.contains("-m-") -> 60
                        else -> 0
                    }
                } else {
                    when {
                        lower.contains("en-us-x-iom") -> 100
                        lower.contains("en-us-x-iol") -> 95
                        lower.contains("en-us-x-tpd") -> 90
                        lower.contains("en-gb-x-rjs") -> 85
                        lower.contains("en-gb-x-gbb") -> 80
                        lower.contains("en-gb-x-gbd") -> 75
                        lower.contains("male") || lower.contains("-m-") -> 60
                        else -> 0
                    }
                }
                if (score <= 0) return@mapNotNull null
                // Strongly prefer local/offline voice so it speaks instantaneously with zero timeout fallback
                val totalScore = score + if (!netReq) 8 else 0
                name to totalScore
            }
            return ranked.maxByOrNull { it.second }?.first
        }

        internal fun parseMono16BitWav(bytes: ByteArray): PcmClip? {
            if (bytes.size < 44) return null
            if (bytes[0] != 'R'.code.toByte() || bytes[1] != 'I'.code.toByte() ||
                bytes[2] != 'F'.code.toByte() || bytes[3] != 'F'.code.toByte()
            ) return null

            var sampleRate = 22_050
            var offset = 12
            var dataStart = -1
            var dataSize = 0

            while (offset + 8 <= bytes.size) {
                val chunkId = String(bytes, offset, 4, Charsets.US_ASCII)
                val chunkSize = ByteBuffer.wrap(bytes, offset + 4, 4)
                    .order(ByteOrder.LITTLE_ENDIAN)
                    .int
                val chunkBodyStart = offset + 8
                if (chunkId == "fmt " && chunkBodyStart + 12 <= bytes.size) {
                    sampleRate = ByteBuffer.wrap(bytes, chunkBodyStart + 4, 4)
                        .order(ByteOrder.LITTLE_ENDIAN)
                        .int
                        .coerceIn(8_000, 48_000)
                } else if (chunkId == "data") {
                    dataStart = chunkBodyStart
                    dataSize = chunkSize.coerceAtMost(bytes.size - chunkBodyStart).coerceAtLeast(0)
                    break
                }
                if (chunkSize < 0) break
                offset = chunkBodyStart + chunkSize + (chunkSize and 1)
            }

            if (dataStart < 0 || dataSize < 2) return null
            val sampleCount = dataSize / 2
            val out = ShortArray(sampleCount)
            val bb = ByteBuffer.wrap(bytes, dataStart, sampleCount * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until sampleCount) {
                out[i] = bb.short
            }
            return PcmClip(samples = out, sampleRate = sampleRate)
        }

        /**
         * Peak-normalizes and applies a warm soft-limiter gain boost so quiet radar clips become
         * clearly audible in a moving car without harsh digital clipping.
         */
        internal fun normalizeAndBoostPcm(
            input: ShortArray,
            targetPeak: Double = 0.92,
            gainBoost: Double = 2.25
        ): ShortArray {
            if (input.isEmpty()) return input
            var maxAbs = 0
            for (s in input) {
                val a = kotlin.math.abs(s.toInt())
                if (a > maxAbs) maxAbs = a
            }
            if (maxAbs < 16) return input
            val normScale = (Short.MAX_VALUE * targetPeak) / maxAbs.toDouble()
            val combinedGain = (normScale * gainBoost).coerceAtMost(18.0)
            val ceiling = Short.MAX_VALUE * targetPeak
            val out = ShortArray(input.size)
            for (i in input.indices) {
                val driven = (input[i].toDouble() * combinedGain) / ceiling
                // Smooth tanh soft-clipper keeps peaks punchy and distortion-free
                val limited = kotlin.math.tanh(driven) * ceiling
                out[i] = limited.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            return out
        }
    }
}

class ConnectivityObserver(context: Context) {
    private val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val _isOnline = MutableStateFlow(checkCurrentlyOnline())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _isOnline.value = checkCurrentlyOnline()
        }

        override fun onLost(network: Network) {
            _isOnline.value = checkCurrentlyOnline()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            _isOnline.value = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
    }

    init {
        runCatching {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm?.registerNetworkCallback(req, callback)
        }
    }

    private fun checkCurrentlyOnline(): Boolean {
        val manager = cm ?: return false
        val active = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun unregister() {
        runCatching { cm?.unregisterNetworkCallback(callback) }
    }
}
