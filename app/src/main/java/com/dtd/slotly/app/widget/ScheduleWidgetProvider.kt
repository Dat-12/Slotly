package com.dtd.slotly.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.RemoteViews
import com.dtd.slotly.R
import com.dtd.slotly.core.Period
import com.dtd.slotly.core.PeriodStatus
import com.dtd.slotly.core.displayDate
import com.dtd.slotly.core.periodStatus
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Widget thời khóa biểu: các dòng tiết được addView trực tiếp vào LinearLayout
 * (không dùng ListView + RemoteViewsService). Nhờ đó tiêu đề ngày và nội dung TKB
 * luôn nằm trong MỘT giao dịch updateAppWidget — launcher chậm (ColorOS) cũng không
 * thể vẽ lệch pha như khi dùng notifyAppWidgetViewDataChanged hai pha.
 *
 * Android không cho ScrollView trong widget (chỉ view có @RemoteView mới inflate được),
 * nên phần TKB tràn màn hình được chia trang bằng nút ▲/▼ thay vì cuộn cảm ứng.
 * BUGS.md P1: một update lỗi không được làm trắng widget.
 */
class ScheduleWidgetProvider : AppWidgetProvider() {

    /** Một dòng trong danh sách đã dựng: period = null là dòng tiêu đề "Học thêm". */
    private data class Entry(val period: Period?, val heightPx: Int)

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        // Đặt lại alarm theo mốc hiện tại mỗi lần widget được cập nhật (case D1–D5).
        WidgetScheduler.scheduleFromSettings(context)
        // Sau khi process bị kill, WidgetState (trạng thái trong RAM) reset về mặc định —
        // đọc lại DataStore + offset ngày đã persist trước khi vẽ.
        WidgetData.init(context)
        WidgetData.refreshSettings()
        drawAll(context, appWidgetManager, appWidgetIds)
    }

    /** Người dùng kéo giãn widget: tính lại số dòng vừa mỗi trang. */
    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        WidgetData.init(context)
        WidgetData.refreshSettings()
        drawAll(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    /** Nút ‹ › / ▲ ▼: vẽ lại toàn bộ widget trong 1 giao dịch, không đặt lại alarm. */
    private fun redraw(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetData.init(context)
        WidgetData.refreshSettings()
        drawAll(context, appWidgetManager, appWidgetIds)
    }

    private fun drawAll(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            try {
                appWidgetManager.updateAppWidget(id, buildViews(context, appWidgetManager, id))
            } catch (e: Exception) {
                android.util.Log.e("TKBWidget", "widget update failed", e)
                appWidgetManager.updateAppWidget(id, RemoteViews(context.packageName, R.layout.schedule_widget))
            }
        }
    }

    /** Các nút gửi broadcast đến đây, đổi ngày/trang đang xem rồi vẽ lại. */
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_PREV_DAY -> {
                WidgetState.dayOffset--
                WidgetState.page = 0
            }
            ACTION_NEXT_DAY -> {
                WidgetState.dayOffset++
                WidgetState.page = 0
            }
            ACTION_PREV_PAGE -> WidgetState.page = (WidgetState.page - 1).coerceAtLeast(0)
            ACTION_NEXT_PAGE -> WidgetState.page++
            else -> return
        }
        // Process có thể bị kill ngay sau broadcast: persist để onUpdate sau đó vẽ đúng trạng thái.
        WidgetData.saveDayOffset(context, WidgetState.dayOffset)
        WidgetData.savePage(context, WidgetState.page)
        val mgr = AppWidgetManager.getInstance(context)
        val ids = mgr.getAppWidgetIds(ComponentName(context, ScheduleWidgetProvider::class.java))
        redraw(context, mgr, ids)
    }

    private fun buildViews(context: Context, mgr: AppWidgetManager, widgetId: Int): RemoteViews {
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

        views.setOnClickPendingIntent(R.id.btn_prev_day, dayAction(context, ACTION_PREV_DAY, 1))
        views.setOnClickPendingIntent(R.id.btn_next_day, dayAction(context, ACTION_NEXT_DAY, 2))
        views.setContentDescription(R.id.btn_prev_day, "Ngày trước")
        views.setContentDescription(R.id.btn_next_day, "Ngày sau")

        val all = WidgetData.serve(shown.dayOfWeek)
        val main = all.filter { !it.extra }
        val extras = all.filter { it.extra }

        val entries = ArrayList<Entry>(all.size + 1)
        for (p in main) entries += Entry(p, periodRowHeightPx(context, p))
        if (extras.isNotEmpty()) {
            entries += Entry(null, sectionHeaderHeightPx(context))
            for (p in extras) entries += Entry(p, periodRowHeightPx(context, p))
        }

        views.removeAllViews(R.id.period_list)
        if (entries.isEmpty()) {
            views.setViewVisibility(R.id.period_list, android.view.View.GONE)
            views.setViewVisibility(R.id.page_bar, android.view.View.GONE)
            views.setViewVisibility(R.id.txt_empty, android.view.View.VISIBLE)
            return views
        }

        val heights = entries.map { it.heightPx }
        // Trang có footer chiếm thêm chỗ; chỉ trừ khi thật sự có nhiều trang.
        val onePage = pageRanges(heights, availableHeightPx(context, mgr, widgetId, reservesFooter = false))
        val pages = if (onePage.size > 1) {
            pageRanges(heights, availableHeightPx(context, mgr, widgetId, reservesFooter = true))
        } else {
            onePage
        }
        val page = WidgetState.page.coerceIn(0, pages.lastIndex)
        WidgetState.page = page

        for (i in pages[page]) {
            val entry = entries[i]
            if (entry.period == null) {
                views.addView(R.id.period_list, sectionHeader(context, theme))
            } else {
                views.addView(R.id.period_list, periodRow(context, entry.period, shown, theme))
            }
        }

        views.setViewVisibility(R.id.period_list, android.view.View.VISIBLE)
        views.setViewVisibility(R.id.txt_empty, android.view.View.GONE)
        val multiPage = pages.size > 1
        views.setViewVisibility(R.id.page_bar, if (multiPage) android.view.View.VISIBLE else android.view.View.GONE)
        if (multiPage) {
            views.setTextViewText(R.id.txt_page, "${page + 1}/${pages.size}")
            views.setTextColor(R.id.txt_page, theme.noteColor)
            views.setTextColor(R.id.btn_prev_page, theme.titleColor)
            views.setTextColor(R.id.btn_next_page, theme.titleColor)
            views.setOnClickPendingIntent(R.id.btn_prev_page, pageAction(context, ACTION_PREV_PAGE, 3))
            views.setOnClickPendingIntent(R.id.btn_next_page, pageAction(context, ACTION_NEXT_PAGE, 4))
            views.setContentDescription(R.id.btn_prev_page, "Trang trước")
            views.setContentDescription(R.id.btn_next_page, "Trang sau")
        }
        return views
    }

    private fun sectionHeader(context: Context, theme: WidgetTheme): RemoteViews {
        val header = RemoteViews(context.packageName, R.layout.widget_section_header)
        header.setTextViewText(R.id.row_section_title, "Học thêm")
        header.setTextColor(R.id.row_section_title, theme.noteColor)
        return header
    }

    /** Vẽ một dòng tiết — logic trạng thái (✓ / ▶ / thường) y như bản ListView trước đây. */
    private fun periodRow(
        context: Context,
        period: Period,
        date: LocalDate,
        theme: WidgetTheme,
    ): RemoteViews {
        val fmt = DateTimeFormatter.ofPattern("HH:mm")
        val views = RemoteViews(context.packageName, R.layout.widget_period_row)
        // Không gắn click mở app: widget không phải nút "mở app" toàn khối, chỉ ‹ › / ▲ ▼ bấm được.

        views.setTextViewText(R.id.row_time, "${period.start.format(fmt)}–${period.end.format(fmt)}")
        views.setTextViewText(R.id.row_subject, period.subject)
        views.setTextColor(R.id.row_time, theme.timeColor)
        views.setTextColor(R.id.row_subject, theme.subjectColor)
        views.setTextColor(R.id.row_note, theme.noteColor)

        if (period.note.isBlank()) {
            views.setViewVisibility(R.id.row_note, android.view.View.GONE)
        } else {
            views.setViewVisibility(R.id.row_note, android.view.View.VISIBLE)
            views.setTextViewText(R.id.row_note, period.note)
        }

        when (periodStatus(period, date, LocalDateTime.now())) {
            PeriodStatus.DONE -> {
                // shortcut: alpha từng view cần setViewAlpha API 31+, dùng màu chữ mờ cho mọi API.
                views.setTextColor(R.id.row_subject, withAlpha(theme.subjectColor, theme.doneAlpha))
                views.setTextColor(R.id.row_time, withAlpha(theme.timeColor, theme.doneAlpha))
                views.setTextColor(R.id.row_note, withAlpha(theme.noteColor, theme.doneAlpha))
                views.setInt(R.id.row_root, "setBackgroundColor", Color.TRANSPARENT)
                views.setTextViewText(R.id.row_state, "✓")
                views.setTextColor(R.id.row_state, withAlpha(theme.timeColor, theme.doneAlpha))
            }
            PeriodStatus.ONGOING -> {
                views.setInt(R.id.row_root, "setBackgroundResource", R.drawable.widget_row_ongoing)
                views.setTextViewText(R.id.row_state, "▶")
                views.setTextColor(R.id.row_state, theme.subjectColor)
            }
            PeriodStatus.UPCOMING -> {
                views.setInt(R.id.row_root, "setBackgroundColor", Color.TRANSPARENT)
                views.setTextViewText(R.id.row_state, "")
            }
        }
        return views
    }

    /** Chiều cao ước lượng của một dòng tiết (padding + dòng môn + dòng ghi chú nếu có). */
    private fun periodRowHeightPx(context: Context, period: Period): Int {
        val metrics = context.resources.displayMetrics
        val linePx = metrics.scaledDensity
        val subject = 14f * linePx * 1.4f
        val note = if (period.note.isBlank()) 0f else 11f * linePx * 1.4f
        return (subject + note + 10f * metrics.density).toInt()
    }

    private fun sectionHeaderHeightPx(context: Context): Int {
        val metrics = context.resources.displayMetrics
        return (11f * metrics.scaledDensity * 1.4f + 10f * metrics.density).toInt()
    }

    /**
     * Chiều cao còn lại cho danh sách tiết: chiều cao widget trừ padding, hàng nút ngày
     * (Button mặc định 48dp) và footer phân trang nếu có.
     */
    private fun availableHeightPx(
        context: Context,
        mgr: AppWidgetManager,
        widgetId: Int,
        reservesFooter: Boolean,
    ): Int {
        val minHeightDp = mgr.getAppWidgetOptions(widgetId)
            .getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
            .takeIf { it > 0 } ?: 250
        val reservedDp = 16 + 48 + 4 + if (reservesFooter) 32 else 0
        return maxOf(1, ((minHeightDp - reservedDp) * context.resources.displayMetrics.density).toInt())
    }

    private fun withAlpha(argb: Int, alpha: Float): Int = (argb and 0x00FFFFFF) or ((alpha * 255).toInt() shl 24)

    private fun dayAction(context: Context, action: String, requestCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, requestCode,
            Intent(context, ScheduleWidgetProvider::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun pageAction(context: Context, action: String, requestCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, requestCode,
            Intent(context, ScheduleWidgetProvider::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    companion object {
        const val ACTION_PREV_DAY = "com.dtd.slotly.PREV_DAY"
        const val ACTION_NEXT_DAY = "com.dtd.slotly.NEXT_DAY"
        const val ACTION_PREV_PAGE = "com.dtd.slotly.PREV_PAGE"
        const val ACTION_NEXT_PAGE = "com.dtd.slotly.NEXT_PAGE"

        /** Vẽ lại mọi widget của app — dùng bởi CutoverReceiver và khi cài đặt đổi. */
        fun refreshAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, ScheduleWidgetProvider::class.java))
            ScheduleWidgetProvider().onUpdate(context, mgr, ids)
        }
    }
}
