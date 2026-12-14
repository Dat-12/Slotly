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
 * Widget thời khóa biểu: header cố định (‹ › + ngày) + ListView cuộn bên dưới.
 *
 * Widget không cho ScrollView trong RemoteViews, nên muốn cuộn được phải dùng
 * ListView + RemoteViewsService. Header nằm ngoài ListView để không cuộn theo.
 * Chống lệch pha tiêu đề/danh sách trên launcher chậm (ColorOS): mỗi lần vẽ chỉ
 * gọi MỘT updateAppWidget, và adapter đổi data URI nên ListView nạp lại trong
 * cùng giao dịch đó — không có notifyAppWidgetViewDataChanged (giao dịch thứ hai
 * từng bị ColorOS trễ ~1s).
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
                // Một giao dịch duy nhất: tiêu đề + danh sách áp cùng lúc, không lệch pha.
                appWidgetManager.updateAppWidget(id, buildViews(context, id))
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
            WidgetState.glassMode,
        )
        views.setImageViewResource(R.id.widget_bg_image, theme.backgroundRes)
        // Màu CUSTOM dùng lớp tint riêng: ẩn/hiện thay vì xoá filter (RemoteViews không set null được).
        if (theme.bgColor != null) {
            views.setViewVisibility(R.id.widget_bg_tint, android.view.View.VISIBLE)
            views.setInt(R.id.widget_bg_tint, "setColorFilter", theme.bgColor)
        } else {
            views.setViewVisibility(R.id.widget_bg_tint, android.view.View.GONE)
        }

        // shortcut: alpha qua setFloat(View.setAlpha), máy cũ giữ nền đặc.
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            views.setFloat(R.id.root, "setAlpha", WidgetState.backgroundAlpha / 100f)
        }

        views.setTextViewText(R.id.row_day_title, WidgetState.displayTitle())
        views.setTextColor(R.id.row_day_title, theme.titleColor)
        views.setTextColor(R.id.btn_prev_day, theme.titleColor)
        views.setTextColor(R.id.btn_next_day, theme.titleColor)
        views.setContentDescription(R.id.btn_prev_day, "Ngày trước")
        views.setContentDescription(R.id.btn_next_day, "Ngày sau")
        views.setOnClickPendingIntent(R.id.btn_prev_day, shiftIntent(context, -1))
        views.setOnClickPendingIntent(R.id.btn_next_day, shiftIntent(context, 1))

        // data URI đổi mỗi lần vẽ: buộc ListView khởi tạo lại dataset trong cùng giao dịch
        // updateAppWidget (không cần notifyAppWidgetViewDataChanged).
        val adapter = Intent(context, ScheduleRemoteViewsService::class.java).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            data = Uri.parse("slotly://widget/$widgetId/${System.nanoTime()}")
        }
        views.setRemoteAdapter(R.id.period_list, adapter)
        return views
    }

    private fun shiftIntent(context: Context, shift: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            if (shift < 0) 10 else 11,
            Intent(context, ScheduleWidgetProvider::class.java)
                .setAction(ACTION_DAY_SHIFT)
                .putExtra(EXTRA_DAY_SHIFT, shift),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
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
