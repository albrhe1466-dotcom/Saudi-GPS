package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppLanguage
import com.example.model.AppSettings
import com.example.model.DistanceUnit
import com.example.model.MapLayer
import com.example.model.RoutePreference
import com.example.model.VoiceStylePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.saudiGpsDataStore by preferencesDataStore(name = "saudi_gps_settings")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val DISTANCE_UNIT = stringPreferencesKey("distance_unit")
        val VOICE_GUIDANCE = booleanPreferencesKey("voice_guidance")
        val AUTO_REROUTE = booleanPreferencesKey("auto_reroute")
        val MAP_MATCHING = booleanPreferencesKey("map_matching")
        val FORCE_OFFLINE = booleanPreferencesKey("force_offline")
        val REALISTIC_MODE = booleanPreferencesKey("realistic_mode")
        val DEFAULT_MAP_LAYER = stringPreferencesKey("default_map_layer")
        val DEFAULT_PREFERENCE = stringPreferencesKey("default_route_preference")
        val SELECTED_VOICE_ID = stringPreferencesKey("selected_voice_id")
        val VOICE_STYLE_PRESET = stringPreferencesKey("voice_style_preset")
        val DISMISSED_UPDATE_VERSION_CODE = intPreferencesKey("dismissed_update_version_code")
    }

    val dismissedUpdateVersionCodeFlow: Flow<Int> = context.saudiGpsDataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs -> prefs[Keys.DISMISSED_UPDATE_VERSION_CODE] ?: 0 }

    val settingsFlow: Flow<AppSettings> = context.saudiGpsDataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs ->
            AppSettings(
                language = runCatching {
                    AppLanguage.valueOf(prefs[Keys.LANGUAGE] ?: AppLanguage.ARABIC.name)
                }.getOrDefault(AppLanguage.ARABIC),
                distanceUnit = runCatching {
                    DistanceUnit.valueOf(prefs[Keys.DISTANCE_UNIT] ?: DistanceUnit.KILOMETERS.name)
                }.getOrDefault(DistanceUnit.KILOMETERS),
                voiceGuidanceEnabled = prefs[Keys.VOICE_GUIDANCE] ?: true,
                autoRerouteEnabled = prefs[Keys.AUTO_REROUTE] ?: true,
                mapMatchingEnabled = prefs[Keys.MAP_MATCHING] ?: true,
                forceOfflineMode = prefs[Keys.FORCE_OFFLINE] ?: false,
                realisticModeEnabled = prefs[Keys.REALISTIC_MODE] ?: false,
                defaultMapLayer = runCatching {
                    MapLayer.valueOf(prefs[Keys.DEFAULT_MAP_LAYER] ?: MapLayer.SATELLITE.name)
                }.getOrDefault(MapLayer.SATELLITE),
                defaultRoutePreference = runCatching {
                    RoutePreference.valueOf(prefs[Keys.DEFAULT_PREFERENCE] ?: RoutePreference.FASTEST.name)
                }.getOrDefault(RoutePreference.FASTEST),
                selectedVoiceId = prefs[Keys.SELECTED_VOICE_ID] ?: "",
                voiceStylePreset = runCatching {
                    VoiceStylePreset.valueOf(prefs[Keys.VOICE_STYLE_PRESET] ?: VoiceStylePreset.CLEAR.name)
                }.getOrDefault(VoiceStylePreset.CLEAR)
            )
        }

    suspend fun updateLanguage(language: AppLanguage) {
        context.saudiGpsDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun updateDistanceUnit(unit: DistanceUnit) {
        context.saudiGpsDataStore.edit { it[Keys.DISTANCE_UNIT] = unit.name }
    }

    suspend fun updateVoiceGuidance(enabled: Boolean) {
        context.saudiGpsDataStore.edit { it[Keys.VOICE_GUIDANCE] = enabled }
    }

    suspend fun updateAutoReroute(enabled: Boolean) {
        context.saudiGpsDataStore.edit { it[Keys.AUTO_REROUTE] = enabled }
    }

    suspend fun updateMapMatching(enabled: Boolean) {
        context.saudiGpsDataStore.edit { it[Keys.MAP_MATCHING] = enabled }
    }

    suspend fun updateForceOffline(enabled: Boolean) {
        context.saudiGpsDataStore.edit { it[Keys.FORCE_OFFLINE] = enabled }
    }

    suspend fun updateRealisticMode(enabled: Boolean) {
        context.saudiGpsDataStore.edit { it[Keys.REALISTIC_MODE] = enabled }
    }

    suspend fun updateDefaultMapLayer(layer: MapLayer) {
        context.saudiGpsDataStore.edit { it[Keys.DEFAULT_MAP_LAYER] = layer.name }
    }

    suspend fun updateDefaultPreference(pref: RoutePreference) {
        context.saudiGpsDataStore.edit { it[Keys.DEFAULT_PREFERENCE] = pref.name }
    }

    suspend fun updateSelectedVoiceId(voiceId: String) {
        context.saudiGpsDataStore.edit { it[Keys.SELECTED_VOICE_ID] = voiceId }
    }

    suspend fun updateVoiceStylePreset(preset: VoiceStylePreset) {
        context.saudiGpsDataStore.edit { it[Keys.VOICE_STYLE_PRESET] = preset.name }
    }

    suspend fun updateDismissedUpdateVersionCode(versionCode: Int) {
        context.saudiGpsDataStore.edit { it[Keys.DISMISSED_UPDATE_VERSION_CODE] = versionCode }
    }
}
