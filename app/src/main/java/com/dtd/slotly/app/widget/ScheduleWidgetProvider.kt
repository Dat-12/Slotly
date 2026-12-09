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
 * ListView + RemoteViewsService. Tiêu đề ngày và nút ‹ › nằm ở dòng 0 của chính
 * ListView (xem ScheduleRemoteViewsFactory) nên tiêu đề + TKB luôn nạp chung một
 * dataset — không lệch pha trên launcher chậm (ColorOS) và không có khoảng trống trên.
 * Nút trong ListView dùng PendingIntent template + fill-in intent (quy định của collection).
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

    /** Nút ‹ › (fill-in từ template): đổi ngày, persist ngay rồi vẽ lại. */
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != ACTION_DAY_SHIFT) return
        val shift = intent.getIntExtra(EXTRA_DAY_SHIFT, 0)
        if (shift == 0) return
        WidgetState.dayOffset += shift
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

        val adapter = Intent(context, ScheduleRemoteViewsService::class.java).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            // data khác nhau để mỗi widget instance có adapter riêng.
            data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
        }
        views.setRemoteAdapter(R.id.period_list, adapter)
        // Template cho 2 nút ‹ › trong dòng tiêu đề; fill-in intent mang shift -1/+1.
        views.setPendingIntentTemplate(R.id.period_list, dayTemplate(context))
        return views
    }

    private fun dayTemplate(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, 1,
            Intent(context, ScheduleWidgetProvider::class.java).setAction(ACTION_DAY_SHIFT),
            // MUTABLE: hệ thống cần trộn fill-in intent của từng nút vào template.
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )

    companion object {
        const val ACTION_DAY_SHIFT = "com.dtd.slotly.DAY_SHIFT"
        const val EXTRA_DAY_SHIFT = "day_shift"

        /** Vẽ lại mọi widget của app — dùng bởi CutoverReceiver và khi cài đặt đổi. */
        fun refreshAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, ScheduleWidgetProvider::class.java))
            ScheduleWidgetProvider().onUpdate(context, mgr, ids)
        }
    }
}
