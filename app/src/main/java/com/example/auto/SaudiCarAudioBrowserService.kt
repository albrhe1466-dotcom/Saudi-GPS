package com.example.auto

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import com.example.R
import android.support.v4.media.MediaBrowserCompat
import android.support.v4.media.MediaDescriptionCompat
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.media.MediaBrowserServiceCompat
import androidx.media.session.MediaButtonReceiver
import com.example.data.saudi.SaudiAtlasData
import com.example.engine.VoiceGuidanceEngine
import com.example.model.AppLanguage
import com.example.model.GeoMath
import com.example.model.SaudiLanguagePurifier
import com.example.model.SaudiPlace
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Android Auto Media & Voice Companion Service ([MediaBrowserServiceCompat]).
 *
 * Declaring `<uses name="media" />` alongside `<uses name="template" />` allows Android Auto's
 * "Unknown sources" developer toggle to immediately list **Saudi GPS** inside Android Auto's
 * Customize Launcher for GitHub sideloaded installs, while providing live spoken turn-by-turn
 * route guidance, Saudi speed-camera & road alert readouts, and 1-tap car quick destinations.
 */
class SaudiCarAudioBrowserService : MediaBrowserServiceCompat() {

    private lateinit var mediaSession: MediaSessionCompat
    private lateinit var voiceEngine: VoiceGuidanceEngine
    private var appIconBitmap: Bitmap? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        voiceEngine = VoiceGuidanceEngine(applicationContext)
        appIconBitmap = runCatching {
            BitmapFactory.decodeResource(resources, R.drawable.ic_saudi_gps_emblem)
        }.getOrNull()

        mediaSession = MediaSessionCompat(this, "SaudiGpsCarAudioSession").apply {
            setFlags(
                MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS or
                    MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS
            )
            setCallback(sessionCallback)
            isActive = true
        }
        sessionToken = mediaSession.sessionToken

        publishMetadataAndState(SaudiNavigationBridge.snapshot.value, isSpeaking = false)

        serviceScope.launch {
            SaudiNavigationBridge.snapshot.collect { snap ->
                publishMetadataAndState(snap, isSpeaking = snap.isNavigating)
                notifyChildrenChanged(ROOT_ID)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        MediaButtonReceiver.handleIntent(mediaSession, intent)
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onDestroy() {
        serviceScope.cancel()
        runCatching { voiceEngine.shutdown() }
        mediaSession.isActive = false
        mediaSession.release()
        super.onDestroy()
    }

    override fun onGetRoot(
        clientPackageName: String,
        clientUid: Int,
        rootHints: Bundle?
    ): BrowserRoot {
        val extras = Bundle().apply {
            putBoolean("android.media.browse.CONTENT_STYLE_SUPPORTED", true)
            putBoolean("android.media.browse.SEARCH_SUPPORTED", true)
            putInt("android.media.browse.CONTENT_STYLE_BROWSABLE_HINT", 1)
            putInt("android.media.browse.CONTENT_STYLE_PLAYABLE_HINT", 1)
        }
        return BrowserRoot(ROOT_ID, extras)
    }

    override fun onLoadChildren(
        parentId: String,
        result: Result<MutableList<MediaBrowserCompat.MediaItem>>
    ) {
        val snap = SaudiNavigationBridge.snapshot.value
        val isAr = snap.language == AppLanguage.ARABIC
        val items = mutableListOf<MediaBrowserCompat.MediaItem>()

        when (parentId) {
            ROOT_ID -> {
                // 1. Live Route Voice Status / Readout
                val activeStep = snap.activeRoute?.steps?.getOrNull(snap.currentStepIndex)
                val statusTitle = if (snap.isNavigating && activeStep != null) {
                    activeStep.instruction(snap.language)
                } else {
                    if (isAr) "قراءة حالة الملاحة والسرعة" else "Read Live Navigation Status"
                }
                val statusSub = if (snap.isNavigating) {
                    val eta = GeoMath.formatDuration(snap.remainingDurationSeconds, snap.language)
                    val dist = GeoMath.formatDistance(snap.remainingDistanceMeters, snap.distanceUnit, snap.language)
                    "$eta • $dist"
                } else {
                    if (isAr) "جي بي إس السعودي جاهز على شاشة السيارة" else "Saudi GPS ready on car display"
                }
                items += playableItem(ID_READ_STATUS, statusTitle, statusSub)

                // 2. Active Navigation Quick Controls
                if (snap.isNavigating) {
                    items += playableItem(
                        ID_REROUTE,
                        if (isAr) "إعادة حساب أسرع مسار" else "Reroute to Fastest Path",
                        if (isAr) "تحديث المسار فوراً" else "Recalculate route now"
                    )
                    items += playableItem(
                        ID_STOP_NAV,
                        if (isAr) "إيقاف الملاحة الحالية" else "Stop Active Navigation",
                        if (isAr) "إنهاء التوجيه الصوتي والمسار" else "End guidance and clear route"
                    )
                }

                // 3. Speed Camera & Hazard Alert Chime Check
                items += playableItem(
                    ID_ALERT_SUMMARY,
                    if (isAr) "تنبيهات ساهر وحالة الطريق" else "Speed Camera & Road Alerts",
                    if (snap.onRouteAlerts.isNotEmpty()) {
                        if (isAr) "${snap.onRouteAlerts.size} تنبيهات على مسارك" else "${snap.onRouteAlerts.size} alerts ahead on route"
                    } else {
                        if (isAr) "الطريق سالك — اضغط لفحص التنبيهات" else "Road clear — tap to check alerts"
                    }
                )

                // 4. Quick Saudi Destinations folder
                items += browsableItem(
                    ID_DESTINATIONS_FOLDER,
                    if (isAr) "وجهات سعودية سريعة" else "Quick Saudi Destinations",
                    if (isAr) "الرياض • جدة • مكة • المدينة • الدمام" else "Riyadh • Jeddah • Makkah • Madinah • Dammam"
                )
            }

            ID_DESTINATIONS_FOLDER -> {
                val quickPlaces = (snap.savedPlaces + SaudiAtlasData.allPlaces)
                    .distinctBy { it.id }
                    .take(10)
                quickPlaces.forEach { place ->
                    items += playableItem(
                        mediaId = "$PREFIX_DEST${place.id}",
                        title = place.displayName(snap.language),
                        subtitle = if (isAr) "${place.displayRegion(snap.language)} • اضغط لبدء الملاحة" else "${place.displayRegion(snap.language)} • Tap to start navigation"
                    )
                }
            }
        }

        result.sendResult(items)
    }

    private fun playableItem(mediaId: String, title: String, subtitle: String): MediaBrowserCompat.MediaItem {
        val desc = MediaDescriptionCompat.Builder()
            .setMediaId(mediaId)
            .setTitle(title)
            .setSubtitle(subtitle)
            .build()
        return MediaBrowserCompat.MediaItem(desc, MediaBrowserCompat.MediaItem.FLAG_PLAYABLE)
    }

    private fun browsableItem(mediaId: String, title: String, subtitle: String): MediaBrowserCompat.MediaItem {
        val desc = MediaDescriptionCompat.Builder()
            .setMediaId(mediaId)
            .setTitle(title)
            .setSubtitle(subtitle)
            .build()
        return MediaBrowserCompat.MediaItem(desc, MediaBrowserCompat.MediaItem.FLAG_BROWSABLE)
    }

    private val sessionCallback = object : MediaSessionCompat.Callback() {
        override fun onPlay() {
            speakCurrentGuidance()
        }

        override fun onPause() {
            voiceEngine.resetDedupe()
            publishMetadataAndState(SaudiNavigationBridge.snapshot.value, isSpeaking = false)
        }

        override fun onStop() {
            voiceEngine.resetDedupe()
            publishMetadataAndState(SaudiNavigationBridge.snapshot.value, isSpeaking = false)
        }

        override fun onPlayFromMediaId(mediaId: String?, extras: Bundle?) {
            val id = mediaId ?: return
            val snap = SaudiNavigationBridge.snapshot.value
            val isAr = snap.language == AppLanguage.ARABIC
            when {
                id == ID_READ_STATUS -> speakCurrentGuidance()
                id == ID_REROUTE -> {
                    SaudiNavigationBridge.requestReroute()
                    speakText(if (isAr) "جاري إعادة حساب أفضل مسار" else "Recalculating the fastest route", snap.language)
                }
                id == ID_STOP_NAV -> {
                    SaudiNavigationBridge.requestStopNavigation()
                    speakText(if (isAr) "تم إيقاف الملاحة" else "Navigation stopped", snap.language)
                }
                id == ID_ALERT_SUMMARY -> {
                    val alert = snap.activeRoadAlert ?: snap.onRouteAlerts.firstOrNull()?.toProximityAlert()
                    val msg = if (alert != null) {
                        val dist = GeoMath.formatDistance(alert.distanceMeters, snap.distanceUnit, snap.language)
                        val title = SaudiLanguagePurifier.purify(if (isAr) alert.titleAr else alert.titleEn, snap.language)
                        if (isAr) "انتبه، $title بعد $dist" else "Caution, $title in $dist"
                    } else {
                        if (isAr) "لا توجد كاميرات ساهر أو حوادث قريبة حالياً" else "No speed cameras or hazards detected ahead"
                    }
                    speakText(msg, snap.language)
                }
                id.startsWith(PREFIX_DEST) -> {
                    val placeId = id.removePrefix(PREFIX_DEST)
                    val target: SaudiPlace? = (snap.savedPlaces + SaudiAtlasData.allPlaces).firstOrNull { it.id == placeId }
                    if (target != null) {
                        SaudiNavigationBridge.requestStartNavigation(target)
                        val pureDest = target.displayName(snap.language)
                        speakText(
                            if (isAr) "بدء الملاحة إلى $pureDest" else "Starting navigation to $pureDest",
                            snap.language
                        )
                    }
                }
            }
        }

        override fun onPlayFromSearch(query: String?, extras: Bundle?) {
            val q = query?.trim().orEmpty()
            if (q.isBlank()) {
                speakCurrentGuidance()
                return
            }
            val snap = SaudiNavigationBridge.snapshot.value
            val match = (snap.savedPlaces + SaudiAtlasData.allPlaces).firstOrNull {
                it.nameAr.contains(q, ignoreCase = true) ||
                    it.nameEn.contains(q, ignoreCase = true) ||
                    it.regionAr.contains(q, ignoreCase = true) ||
                    it.regionEn.contains(q, ignoreCase = true)
            }
            if (match != null) {
                SaudiNavigationBridge.requestStartNavigation(match)
                val isAr = snap.language == AppLanguage.ARABIC
                val pureDest = match.displayName(snap.language)
                speakText(
                    if (isAr) "جاري التوجيه إلى $pureDest" else "Navigating to $pureDest",
                    snap.language
                )
            } else {
                speakCurrentGuidance()
            }
        }

        override fun onMediaButtonEvent(mediaButtonEvent: Intent?): Boolean {
            return super.onMediaButtonEvent(mediaButtonEvent)
        }
    }

    private fun speakCurrentGuidance() {
        val snap = SaudiNavigationBridge.snapshot.value
        val isAr = snap.language == AppLanguage.ARABIC
        val step = snap.activeRoute?.steps?.getOrNull(snap.currentStepIndex)
        val text = if (snap.isNavigating && step != null) {
            val dist = GeoMath.formatDistance(snap.distanceToNextStepMeters, snap.distanceUnit, snap.language)
            val eta = GeoMath.formatDuration(snap.remainingDurationSeconds, snap.language)
            if (isAr) "بعد $dist، ${step.instructionAr}. الوقت المتبقي $eta"
            else "In $dist, ${step.instructionEn}. $eta remaining"
        } else {
            if (isAr) "جي بي إس السعودي متصل بشاشة سيارتك وجاهز للملاحة في أنحاء المملكة"
            else "Saudi GPS is connected to your car and ready to navigate across Saudi Arabia"
        }
        speakText(text, snap.language)
    }

    private fun speakText(text: String, language: AppLanguage) {
        voiceEngine.speak(
            message = text,
            language = language,
            isOnline = true,
            dedupeKey = "car_audio_${System.currentTimeMillis() / 1500L}"
        )
        publishMetadataAndState(SaudiNavigationBridge.snapshot.value, isSpeaking = true)
    }

    private fun publishMetadataAndState(snap: CarNavigationSnapshot, isSpeaking: Boolean) {
        val isAr = snap.language == AppLanguage.ARABIC
        val step = snap.activeRoute?.steps?.getOrNull(snap.currentStepIndex)
        val title = SaudiLanguagePurifier.purify(
            if (snap.isNavigating && step != null) {
                step.instruction(snap.language)
            } else {
                if (isAr) "جي بي إس السعودي • شاشة السيارة" else "Saudi GPS • Car Display"
            },
            snap.language
        )
        val artist = SaudiLanguagePurifier.purify(
            if (snap.isNavigating) {
                val eta = GeoMath.formatDuration(snap.remainingDurationSeconds, snap.language)
                val dist = GeoMath.formatDistance(snap.remainingDistanceMeters, snap.distanceUnit, snap.language)
                "$eta • $dist"
            } else {
                if (isAr) "اختر وجهة أو اضغط لسماع حالة الطريق" else "Pick a destination or tap for live guidance"
            },
            snap.language
        )

        val metaBuilder = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_MEDIA_ID, ID_READ_STATUS)
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, artist)
            .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, if (isAr) "جي بي إس السعودي" else "Saudi GPS")
        appIconBitmap?.let { bmp ->
            metaBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, bmp)
            metaBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, bmp)
        }
        mediaSession.setMetadata(metaBuilder.build())
        val playbackState = if (isSpeaking) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED
        mediaSession.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(
                    PlaybackStateCompat.ACTION_PLAY or
                        PlaybackStateCompat.ACTION_PAUSE or
                        PlaybackStateCompat.ACTION_STOP or
                        PlaybackStateCompat.ACTION_PLAY_FROM_MEDIA_ID or
                        PlaybackStateCompat.ACTION_PLAY_FROM_SEARCH
                )
                .setState(playbackState, 0L, 1f)
                .build()
        )
    }

    companion object {
        private const val ROOT_ID = "saudi_gps_auto_root"
        private const val ID_READ_STATUS = "saudi_read_status"
        private const val ID_REROUTE = "saudi_reroute"
        private const val ID_STOP_NAV = "saudi_stop_nav"
        private const val ID_ALERT_SUMMARY = "saudi_alert_summary"
        private const val ID_DESTINATIONS_FOLDER = "saudi_quick_destinations"
        private const val PREFIX_DEST = "saudi_dest_"
    }
}
