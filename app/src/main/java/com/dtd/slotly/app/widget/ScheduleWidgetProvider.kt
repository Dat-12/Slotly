package com.dtd.slotly.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import com.dtd.slotly.R

/**
 * Widget thời khóa biểu: ListView (cuộn được) + nút ‹ › đổi ngày.
 *
 * Widget không cho ScrollView trong RemoteViews, nên muốn cuộn được phải dùng
 * ListView + RemoteViewsService. Tiêu đề ngày nằm ở dòng 0 của chính ListView
 * (xem ScheduleRemoteViewsFactory) để tiêu đề và nội dung TKB luôn nạp chung một
 * dataset — tránh lệch pha khi launcher chậm (ColorOS) như bản tách 2 giao dịch.
 *
 * BUGS.md P1: một update lỗi không được làm trắng widget.
 */
class ScheduleWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        // Đặt lại alarm theo mốc hiện tại mỗi lần widget được cập nhật (case D1–D5).
        WidgetScheduler.scheduleFromSettings(context)
        redraw(context, appWidgetManager, appWidgetIds)
    }

    /** Người dùng kéo giãn widget: vẽ lại để danh sách chiếm đúng chiều cao mới. */
    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle,
    ) {
        redraw(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    /** Nút ‹ ›: đổi ngày, persist ngay rồi vẽ lại toàn bộ widget. */
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_PREV_DAY -> WidgetState.dayOffset--
            ACTION_NEXT_DAY -> WidgetState.dayOffset++
            else -> return
        }
        // Process có thể bị kill ngay sau broadcast: persist để onUpdate sau đó vẽ đúng ngày.
        WidgetData.saveDayOffset(context, WidgetState.dayOffset)
        val mgr = AppWidgetManager.getInstance(context)
        val ids = mgr.getAppWidgetIds(ComponentName(context, ScheduleWidgetProvider::class.java))
        redraw(context, mgr, ids)
    }

    private fun redraw(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        // Sau khi process bị kill, WidgetState (trong RAM) reset — đọc lại DataStore + offset đã persist.
        WidgetData.init(context)
        WidgetData.refreshSettings()
        for (id in appWidgetIds) {
            try {
                appWidgetManager.updateAppWidget(id, buildViews(context, id))
                // Nạp lại dataset cho ListView: tiêu đề ngày là dòng 0 nên đổi cùng lúc với TKB.
                appWidgetManager.notifyAppWidgetViewDataChanged(id, R.id.period_list)
            } catch (e: Exception) {
                android.util.Log.e("TKBWidget", "widget update failed", e)
                appWidgetManager.updateAppWidget(id, RemoteViews(context.packageName, R.layout.schedule_widget))
            }
        }
    }

    private fun buildViews(context: Context, widgetId: Int): RemoteViews {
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

        views.setOnClickPendingIntent(R.id.btn_prev_day, dayAction(context, ACTION_PREV_DAY, 1))
        views.setOnClickPendingIntent(R.id.btn_next_day, dayAction(context, ACTION_NEXT_DAY, 2))
        views.setContentDescription(R.id.btn_prev_day, "Ngày trước")
        views.setContentDescription(R.id.btn_next_day, "Ngày sau")

        val adapter = Intent(context, ScheduleRemoteViewsService::class.java).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            // data khác nhau để mỗi widget instance có adapter riêng.
            data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
        }
        views.setRemoteAdapter(R.id.period_list, adapter)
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
