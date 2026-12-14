package com.dtd.slotly.app.widget

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.dtd.slotly.R
import com.dtd.slotly.core.OneTimeEvent
import com.dtd.slotly.core.Period
import com.dtd.slotly.core.PeriodStatus
import com.dtd.slotly.core.periodStatus
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Service cấp dữ liệu cho ListView của widget — ListView là view cuộn được duy nhất trong RemoteViews. */
class ScheduleRemoteViewsService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        ScheduleRemoteViewsFactory(applicationContext)
}

/**
 * Các dòng tiết (nhóm "Học thêm" tách riêng), cuối là "Không có tiết nào" khi trống.
 * Header ngày + nút ‹ › nằm ngoài ListView (schedule_widget.xml) nên không cuộn theo.
 */
class ScheduleRemoteViewsFactory(private val context: Context) : RemoteViewsService.RemoteViewsFactory {

    private val fmt = DateTimeFormatter.ofPattern("HH:mm")

    private data class Row(val kind: Int, val period: Period? = null, val event: OneTimeEvent? = null)

    private var rows: List<Row> = emptyList()
    private var shown: LocalDate = LocalDate.now()

    override fun onCreate() = rebuild()

    override fun onDestroy() {}

    override fun onDataSetChanged() = rebuild()

    private fun rebuild() {
        WidgetData.init(context)
        WidgetData.refreshSettings()
        shown = WidgetState.displayDate()
        val items = WidgetData.serve(shown.dayOfWeek)
        val main = items.filter { !it.extra }
        val extras = items.filter { it.extra }
        // Sự kiện một lần lên dòng đầu, trên mọi tiết.
        val events = WidgetData.serveEvents(shown)

        val out = ArrayList<Row>(items.size + events.size + 2)
        for (e in events) out += Row(KIND_EVENT, event = e)
        for (p in main) out += Row(KIND_PERIOD, p)
        if (extras.isNotEmpty()) {
            out += Row(KIND_SECTION)
            for (p in extras) out += Row(KIND_PERIOD, p)
        }
        if (items.isEmpty() && events.isEmpty()) out += Row(KIND_EMPTY)
        rows = out
    }

    override fun getCount() = rows.size

    override fun getViewAt(position: Int): RemoteViews {
        val row = rows.getOrNull(position) ?: return RemoteViews(context.packageName, R.layout.widget_empty_row)
        val theme = WidgetTheme.resolve(
            WidgetState.style,
            WidgetState.materialColorMode,
            WidgetState.materialCustomColor,
            WidgetState.minimalTheme,
            WidgetState.glassMode,
        )
        return when (row.kind) {
            KIND_EVENT -> eventRow(row.event!!, theme)
            KIND_SECTION -> RemoteViews(context.packageName, R.layout.widget_section_header).apply {
                setTextViewText(R.id.row_section_title, "Học thêm")
                setTextColor(R.id.row_section_title, theme.noteColor)
            }
            KIND_EMPTY -> RemoteViews(context.packageName, R.layout.widget_empty_row).apply {
                setTextColor(R.id.row_empty_text, theme.noteColor)
            }
            else -> periodRow(row.period!!, theme)
        }
    }

    /** Dòng sự kiện một lần — luôn nằm trên cùng danh sách. */
    private fun eventRow(event: OneTimeEvent, theme: WidgetTheme): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_event_row)
        views.setTextViewText(R.id.event_time, event.start?.format(fmt) ?: "Cả ngày")
        views.setTextViewText(R.id.event_title, event.title)
        views.setTextColor(R.id.event_time, theme.timeColor)
        views.setTextColor(R.id.event_title, theme.subjectColor)
        views.setTextColor(R.id.event_badge, theme.noteColor)
        return views
    }

    /** Logic trạng thái (✓ / ▶ / mờ) giữ nguyên như bản ListView v1.1.3. */
    private fun periodRow(period: Period, theme: WidgetTheme): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_period_row)
        // Không gắn click: chạm vào widget không được mở app (hồi quy v1.1.4).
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

        when (periodStatus(period, shown, LocalDateTime.now())) {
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

    private fun withAlpha(argb: Int, alpha: Float): Int = (argb and 0x00FFFFFF) or ((alpha * 255).toInt() shl 24)

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount() = 4

    override fun getItemId(position: Int) = position.toLong()

    // false: sau khi đổi ngày, cùng vị trí nhưng nội dung khác — phải vẽ lại, không tái dùng theo id.
    override fun hasStableIds() = false

    private companion object {
        const val KIND_PERIOD = 0
        const val KIND_SECTION = 1
        const val KIND_EMPTY = 2
        const val KIND_EVENT = 3
    }
}
