package com.dtd.slotly.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.dtd.slotly.app.MainActivity
import com.dtd.slotly.R
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Widget thời khóa biểu: ListView tiết + nút ‹ › đổi ngày.
 * BUGS.md P1: một update lỗi không được làm trắng widget.
 */
class ScheduleWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        // Đặt lại alarm theo mốc hiện tại mỗi lần widget được cập nhật (case D1–D5).
        WidgetScheduler.scheduleFromSettings(context)
        // Sau khi process bị kill, WidgetState (trạng thái trong RAM) reset về mặc định —
        // đọc lại DataStore trước khi vẽ, nếu không widget sẽ trắng về theme mặc định.
        WidgetData.init(context)
        WidgetData.refreshSettings()
        for (id in appWidgetIds) {
            try {
                appWidgetManager.updateAppWidget(id, buildViews(context))
            } catch (e: Exception) {
                android.util.Log.e("TKBWidget", "widget update failed", e)
                appWidgetManager.updateAppWidget(id, RemoteViews(context.packageName, R.layout.schedule_widget))
            }
        }
    }

    /** Cập nhật nhẹ cho nút ‹ ›: vẽ lại ngay, không đặt lại alarm (đã đặt ở onUpdate gần nhất). */
    private fun onDayShift(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetData.init(context)
        WidgetData.refreshSettings()
        for (id in appWidgetIds) {
            try {
                appWidgetManager.updateAppWidget(id, buildViews(context))
            } catch (e: Exception) {
                android.util.Log.e("TKBWidget", "widget update failed", e)
            }
        }
    }

    /** Nút mũi tên gửi broadcast đến đây, đổi offset ngày đang xem rồi vẽ lại. */
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_PREV_DAY -> WidgetState.dayOffset--
            ACTION_NEXT_DAY -> WidgetState.dayOffset++
            else -> return
        }
        val mgr = AppWidgetManager.getInstance(context)
        val ids = mgr.getAppWidgetIds(ComponentName(context, ScheduleWidgetProvider::class.java))
        onDayShift(context, mgr, ids)
    }

    private fun buildViews(context: Context): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.schedule_widget)
        val theme = WidgetTheme.resolve(
            WidgetState.style,
            WidgetState.materialColorMode,
            WidgetState.materialCustomColor,
            WidgetState.minimalTheme,
        )
        views.setImageViewResource(R.id.widget_bg_image, theme.backgroundRes)
        if (theme.bgColor != null) {
            views.setInt(R.id.widget_bg_image, "setColorFilter", theme.bgColor)
        }

        // shortcut: alpha qua setFloat(View.setAlpha), máy cũ giữ nền đặc.
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            views.setFloat(R.id.root, "setAlpha", WidgetState.backgroundAlpha / 100f)
        }
        views.setTextColor(R.id.txt_day_title, theme.titleColor)

        val shown = WidgetState.displayDate()
        val dayName = shown.dayOfWeek.getDisplayName(TextStyle.FULL, Locale("vi"))
        views.setTextViewText(
            R.id.txt_day_title,
            "$dayName ${shown.format(DateTimeFormatter.ofPattern("dd/MM"))}"
        )

        views.setRemoteAdapter(R.id.period_list, Intent(context, ScheduleRemoteViewsService::class.java))
        views.setEmptyView(R.id.period_list, R.id.txt_empty)

        views.setOnClickPendingIntent(R.id.btn_prev_day, dayAction(context, ACTION_PREV_DAY, 1))
        views.setOnClickPendingIntent(R.id.btn_next_day, dayAction(context, ACTION_NEXT_DAY, 2))

        val openApp = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setPendingIntentTemplate(R.id.period_list, openApp)
        return views
    }

    private fun dayAction(context: Context, action: String, requestCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, requestCode,
            Intent(context, ScheduleWidgetProvider::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    companion object {
        const val ACTION_PREV_DAY = "com.dtd.slotly.PREV_DAY"
        const val ACTION_NEXT_DAY = "com.dtd.slotly.NEXT_DAY"

        /** Vẽ lại mọi widget của app — dùng bởi CutoverReceiver và khi cài đặt đổi. */
        fun refreshAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, ScheduleWidgetProvider::class.java))
            ScheduleWidgetProvider().onUpdate(context, mgr, ids)
        }
    }
}

/** Service cấp RemoteViewsFactory cho ListView. */
class ScheduleRemoteViewsService : RemoteViewsService() {
    override fun onCreate() {
        super.onCreate()
        WidgetData.init(this)
        WidgetData.refreshSettings()
    }

    override fun onGetViewFactory(intent: Intent): RemoteViewsService.RemoteViewsFactory =
        ScheduleRemoteViewsFactory(this)
}
