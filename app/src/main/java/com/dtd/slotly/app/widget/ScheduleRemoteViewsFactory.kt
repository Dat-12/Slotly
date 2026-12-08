package com.dtd.slotly.app.widget

import android.content.Context
import android.graphics.Color
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.dtd.slotly.R
import com.dtd.slotly.core.Period
import com.dtd.slotly.core.PeriodStatus
import com.dtd.slotly.core.displayDate
import com.dtd.slotly.core.periodStatus
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Render từng dòng tiết theo trạng thái thời gian thực:
 * đã học = chữ mờ + dấu ✓, đang học = nền highlight + ▶, sắp tới = bình thường.
 * Tiết extra (học thêm) nằm sau cùng, tách bằng dòng tiêu đề "Học thêm".
 */
class ScheduleRemoteViewsFactory(private val context: Context) : RemoteViewsService.RemoteViewsFactory {

    private val fmt = DateTimeFormatter.ofPattern("HH:mm")

    /** Dòng của ListView: null = tiêu đề section "Học thêm". */
    private data class Row(val period: Period?)

    private fun rowsFor(day: DayOfWeek): List<Row> {
        val all = WidgetData.serve(day)
        val main = all.filter { !it.extra }.map { Row(it) }
        val extras = all.filter { it.extra }.map { Row(it) }
        return if (extras.isEmpty()) main else main + Row(null) + extras
    }

    private fun theme() = WidgetTheme.resolve(
        WidgetState.style,
        WidgetState.materialColorMode,
        WidgetState.materialCustomColor,
        WidgetState.minimalTheme,
    )

    override fun onCreate() {}
    override fun onDestroy() {}
    override fun onDataSetChanged() { WidgetData.refreshSettings() }
    override fun hasStableIds() = true

    override fun getCount(): Int {
        val date = WidgetState.displayDate()
        return rowsFor(date.dayOfWeek).size
    }

    override fun getViewAt(position: Int): RemoteViews {
        val date = WidgetState.displayDate()
        val theme = theme()
        val row = rowsFor(date.dayOfWeek)[position]
        if (row.period == null) {
            val header = RemoteViews(context.packageName, R.layout.widget_section_header)
            header.setTextViewText(R.id.row_section_title, "Học thêm")
            header.setTextColor(R.id.row_section_title, theme.noteColor)
            return header
        }

        val period = row.period
        val status = periodStatus(period, date, LocalDateTime.now())
        val views = RemoteViews(context.packageName, R.layout.widget_period_row)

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

        when (status) {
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
    override fun getViewTypeCount() = 2
    override fun getItemId(position: Int) = position.toLong()
}

/** Gom trạng thái dùng chung provider + factory: offset ngày đang xem + theme đã chọn. */
object WidgetState {
    var dayOffset: Int = 0
    var style: WidgetStyle = WidgetStyle.MINIMAL
    // Giá trị khởi đầu; đọc thật từ DataStore qua WidgetData.refreshSettings().
    var cutoffMinute: Int = 17 * 60
    var backgroundAlpha: Int = 60
    // Mặc định khớp default của ScheduleRepository flows; đọc thật qua refreshSettings().
    var materialColorMode: String = "AUTO"
    var materialCustomColor: Int = 0xFFD0BCFF.toInt()
    var minimalTheme: String = "WHITE"

    fun displayDate() = displayDate(LocalDateTime.now(), cutoffMinute).plusDays(dayOffset.toLong())
}
