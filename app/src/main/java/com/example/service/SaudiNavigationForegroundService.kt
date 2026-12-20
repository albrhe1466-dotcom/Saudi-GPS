package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.auto.SaudiNavigationBridge
import com.example.model.AppLanguage
import com.example.model.GeoMath
import com.example.model.SaudiLanguagePurifier
import com.example.viewmodel.SaudiGpsUiState

/**
 * Android 14+ / Play-Policy Compliant Foreground Navigation Service (`foregroundServiceType="location"`).
 *
 * Keeps GPS turn-by-turn guidance alive when leaving the app or locking the phone, and renders a
 * high-contrast Royal Saudi Emerald [NotificationCompat.VISIBILITY_PUBLIC] Turn-by-Turn card directly
 * on the Android Lock Screen and Notification Shade (matching Google Maps / Sygic / HERE WeGo).
 */
class SaudiNavigationForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_FROM_NOTIFICATION -> {
                SaudiNavigationBridge.requestStopNavigation()
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE -> {
                val title = intent.getStringExtra(EXTRA_TITLE) ?: getString(R.string.app_name)
                val body = intent.getStringExtra(EXTRA_BODY).orEmpty()
                val subText = intent.getStringExtra(EXTRA_SUBTEXT).orEmpty()
                val nextLine = intent.getStringExtra(EXTRA_NEXT_LINE).orEmpty()
                val isAr = intent.getBooleanExtra(EXTRA_IS_AR, true)

                val notification = buildNotification(
                    context = this,
                    title = title,
                    body = body,
                    subText = subText,
                    nextLine = nextLine,
                    isAr = isAr
                )

                val hasLocationPerm =
                    ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

                val startedForeground = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        if (hasLocationPerm) {
                            ServiceCompat.startForeground(
                                this,
                                NOTIFICATION_ID,
                                notification,
                                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                            )
                            true
                        } else {
                            false
                        }
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                        true
                    }
                }.getOrDefault(false)

                if (!startedForeground) {
                    // Graceful fallback when location permission isn't granted yet: still display lock screen card
                    runCatching {
                        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                        nm.notify(NOTIFICATION_ID, notification)
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopForegroundCompat()
        super.onDestroy()
    }

    private fun stopForegroundCompat() {
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(NOTIFICATION_ID)
        }
    }

    companion object {
        private const val CHANNEL_ID = "saudi_gps_live_navigation"
        private const val NOTIFICATION_ID = 4109
        private const val ACTION_UPDATE = "com.example.service.ACTION_NAV_UPDATE"
        private const val ACTION_STOP_FROM_NOTIFICATION = "com.example.service.ACTION_NAV_STOP"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_BODY = "extra_body"
        private const val EXTRA_SUBTEXT = "extra_subtext"
        private const val EXTRA_NEXT_LINE = "extra_next_line"
        private const val EXTRA_IS_AR = "extra_is_ar"

        fun startOrUpdate(context: Context, state: SaudiGpsUiState) {
            if (Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) return
            val session = state.activeSession ?: run {
                stop(context)
                return
            }
            val lang = state.settings.language
            val isAr = lang == AppLanguage.ARABIC
            val currentStep = session.activeRoute.steps.getOrNull(session.currentStepIndex)
            val nextStep = session.activeRoute.steps.getOrNull(session.currentStepIndex + 1)

            val stepDist = GeoMath.formatDistance(
                session.distanceToNextStepMeters,
                state.settings.distanceUnit,
                lang
            )
            val instruction = currentStep?.instruction(lang)
                ?: session.activeRoute.destination.displayName(lang)
            val title = SaudiLanguagePurifier.purify("$stepDist • $instruction", lang)

            val eta = GeoMath.formatDuration(session.remainingDurationSeconds, lang)
            val remDist = GeoMath.formatDistance(
                session.remainingDistanceMeters,
                state.settings.distanceUnit,
                lang
            )
            val arrival = GeoMath.formatArrivalLabel(session.remainingDurationSeconds, lang)
            val body = SaudiLanguagePurifier.purify("$eta  •  $remDist  •  $arrival", lang)
            val subText = session.activeRoute.destination.displayName(lang)
            val nextLine = if (nextStep != null) {
                SaudiLanguagePurifier.purify(
                    if (isAr) "ثم: ${nextStep.roadName(lang)}" else "Then: ${nextStep.roadName(lang)}",
                    lang
                )
            } else {
                ""
            }

            val intent = Intent(context, SaudiNavigationForegroundService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_BODY, body)
                putExtra(EXTRA_SUBTEXT, subText)
                putExtra(EXTRA_NEXT_LINE, nextLine)
                putExtra(EXTRA_IS_AR, isAr)
            }

            runCatching {
                val hasLocationPerm =
                    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && hasLocationPerm) {
                    ContextCompat.startForegroundService(context, intent)
                } else {
                    ensureChannel(context)
                    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(
                        NOTIFICATION_ID,
                        buildNotification(context, title, body, subText, nextLine, isAr)
                    )
                }
            }
        }

        fun stop(context: Context) {
            if (Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) return
            runCatching {
                context.stopService(Intent(context, SaudiNavigationForegroundService::class.java))
            }
            runCatching {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.cancel(NOTIFICATION_ID)
            }
        }

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        "Saudi GPS Live Navigation",
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = "Live turn-by-turn driving card on Lock Screen and Notification Shade"
                        setSound(null, null)
                        enableVibration(false)
                        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    }
                    nm.createNotificationChannel(channel)
                }
            }
        }

        private fun buildNotification(
            context: Context,
            title: String,
            body: String,
            subText: String,
            nextLine: String,
            isAr: Boolean
        ): Notification {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPi = PendingIntent.getActivity(
                context,
                410,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val stopIntent = Intent(context, SaudiNavigationForegroundService::class.java).apply {
                action = ACTION_STOP_FROM_NOTIFICATION
            }
            val stopPi = PendingIntent.getService(
                context,
                411,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val expandedText = buildString {
                append(body)
                if (nextLine.isNotBlank()) {
                    append("\n")
                    append(nextLine)
                }
            }

            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setSubText(subText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(expandedText))
                .setColor(0xFF0B6B4F.toInt())
                .setColorized(true)
                .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setShowWhen(false)
                .setContentIntent(openPi)
                .addAction(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    if (isAr) "إيقاف الملاحة" else "Stop",
                    stopPi
                )
                .build()
        }
    }
}
