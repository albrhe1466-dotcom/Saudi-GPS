package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.model.AppLanguage
import com.example.model.GeoMath
import com.example.viewmodel.SaudiGpsUiState

/**
 * Native Android Home Screen Mini Navigation Widget for Saudi GPS:
 * - Active Navigation: displays next turn instruction, live ETA, and distance with 1-tap resume.
 * - Idle: displays 1-tap Home, Work, and Search quick launch buttons.
 */
class SaudiGpsMiniWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            val views = buildRemoteViews(context, state = null)
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }

    companion object {
        const val EXTRA_WIDGET_ACTION = "saudi_gps_widget_action"
        const val ACTION_NAV_HOME = "nav_home"
        const val ACTION_NAV_WORK = "nav_work"
        const val ACTION_OPEN_SEARCH = "open_search"
        const val ACTION_RESUME_NAV = "resume_nav"

        fun updateAllWidgets(context: Context, state: SaudiGpsUiState) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val component = ComponentName(context, SaudiGpsMiniWidgetProvider::class.java)
                val ids = manager.getAppWidgetIds(component)
                if (ids.isEmpty()) return
                val views = buildRemoteViews(context, state)
                for (id in ids) {
                    manager.updateAppWidget(id, views)
                }
            }
        }

        private fun buildRemoteViews(context: Context, state: SaudiGpsUiState?): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_saudi_gps_mini)
            val isAr = state?.settings?.language != AppLanguage.ENGLISH
            val session = state?.activeSession

            if (session != null) {
                val step = session.activeRoute.steps.getOrNull(session.currentStepIndex)
                val distStep = GeoMath.formatDistance(
                    session.distanceToNextStepMeters,
                    state.settings.distanceUnit,
                    state.settings.language
                )
                val eta = GeoMath.formatDuration(session.remainingDurationSeconds, state.settings.language)
                val remDist = GeoMath.formatDistance(
                    session.remainingDistanceMeters,
                    state.settings.distanceUnit,
                    state.settings.language
                )
                views.setTextViewText(
                    R.id.widget_title,
                    step?.instruction(state.settings.language)
                        ?: session.activeRoute.destination.displayName(state.settings.language)
                )
                views.setTextViewText(R.id.widget_badge, "$eta • $remDist")
                views.setTextViewText(
                    R.id.widget_subtitle,
                    if (isAr) "المنعطف القادم بعد $distStep — اضغط للعودة للملاحة"
                    else "Next turn in $distStep — Tap to resume navigation"
                )
            } else {
                views.setTextViewText(R.id.widget_title, if (isAr) "جي بي إس السعودي • الملاحة" else "Saudi GPS")
                views.setTextViewText(
                    R.id.widget_badge,
                    if (isAr) "الملاحة جاهزة" else "GPS Ready"
                )
                views.setTextViewText(
                    R.id.widget_subtitle,
                    if (isAr) "انطلق فوراً إلى المنزل أو العمل أو ابحث عن أي مكان"
                    else "1-tap route to Home, Work, or Search anywhere in KSA"
                )
            }

            views.setTextViewText(R.id.widget_btn_home, if (isAr) "المنزل" else "Home")
            views.setTextViewText(R.id.widget_btn_work, if (isAr) "العمل" else "Work")
            views.setTextViewText(R.id.widget_btn_search, if (isAr) "بحث" else "Search")

            views.setOnClickPendingIntent(
                R.id.widget_root,
                createActionPendingIntent(context, ACTION_RESUME_NAV, 100)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_home,
                createActionPendingIntent(context, ACTION_NAV_HOME, 101)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_work,
                createActionPendingIntent(context, ACTION_NAV_WORK, 102)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_search,
                createActionPendingIntent(context, ACTION_OPEN_SEARCH, 103)
            )
            return views
        }

        private fun createActionPendingIntent(
            context: Context,
            actionKey: String,
            requestCode: Int
        ): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_WIDGET_ACTION, actionKey)
            }
            return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
