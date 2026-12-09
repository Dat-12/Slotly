package com.dtd.slotly.app.widget

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.dtd.slotly.R
import com.dtd.slotly.core.Period
import com.dtd.slotly.core.PeriodStatus
import com.dtd.slotly.core.periodStatus
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Service cấp dữ liệu cho ListView của widget — ListView là view cuộn được duy nhất trong RemoteViews. */
class ScheduleRemoteViewsService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        ScheduleRemoteViewsFactory(applicationContext)
}

/**
 * Dòng 0 là tiêu đề ngày, sau đó là các tiết (nhóm "Học thêm" tách riêng), cuối là
 * "Không có tiết nào" khi trống. Tiêu đề nằm chung dataset với các dòng tiết nên
 * launcher chỉ vẽ lại một lần — không còn cảnh tiêu đề đổi trước, TKB đổi sau 1 giây.
 */
class ScheduleRemoteViewsFactory(private val context: Context) : RemoteViewsService.RemoteViewsFactory {

    private val fmt = DateTimeFormatter.ofPattern("HH:mm")
    private val dayFmt = DateTimeFormatter.ofPattern("dd/MM")

    private data class Row(val kind: Int, val period: Period? = null, val text: String = "")

    private var rows: List<Row> = emptyList()
    private var shown: LocalDate = LocalDate.now()

    override fun onCreate() = rebuild()

    override fun onDestroy() {}

    override fun onDataSetChanged() = rebuild()

    private fun rebuild() {
        WidgetData.init(context)
        WidgetData.refreshSettings()
        shown = WidgetState.displayDate()
        val dayName = shown.dayOfWeek.getDisplayName(TextStyle.FULL, Locale("vi"))
        val items = WidgetData.serve(shown.dayOfWeek)
        val main = items.filter { !it.extra }
        val extras = items.filter { it.extra }

        val out = ArrayList<Row>(items.size + 2)
        out += Row(KIND_DAY, text = "$dayName ${shown.format(dayFmt)}")
        for (p in main) out += Row(KIND_PERIOD, p)
        if (extras.isNotEmpty()) {
            out += Row(KIND_SECTION)
            for (p in extras) out += Row(KIND_PERIOD, p)
        }
        if (items.isEmpty()) out += Row(KIND_EMPTY)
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
        )
        return when (row.kind) {
            KIND_DAY -> RemoteViews(context.packageName, R.layout.widget_day_header).apply {
                setTextViewText(R.id.row_day_title, row.text)
                setTextColor(R.id.row_day_title, theme.titleColor)
                setTextColor(R.id.btn_prev_day, theme.titleColor)
                setTextColor(R.id.btn_next_day, theme.titleColor)
                setContentDescription(R.id.btn_prev_day, "Ngày trước")
                setContentDescription(R.id.btn_next_day, "Ngày sau")
                // Nút nằm trong ListView: chỉ dùng được fill-in intent (trộn vào template của provider).
                setOnClickFillInIntent(
                    R.id.btn_prev_day,
                    Intent().putExtra(ScheduleWidgetProvider.EXTRA_DAY_SHIFT, -1),
                )
                setOnClickFillInIntent(
                    R.id.btn_next_day,
                    Intent().putExtra(ScheduleWidgetProvider.EXTRA_DAY_SHIFT, 1),
                )
            }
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
        const val KIND_DAY = 0
        const val KIND_PERIOD = 1
        const val KIND_SECTION = 2
        const val KIND_EMPTY = 3
    }
}
