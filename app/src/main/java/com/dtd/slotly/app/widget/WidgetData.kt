package com.dtd.slotly.app.widget

import android.content.Context
import com.dtd.slotly.app.data.ScheduleRepository
import com.dtd.slotly.core.OneTimeEvent
import com.dtd.slotly.core.Period
import com.dtd.slotly.core.displayDate
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Cầu từ widget (RemoteViewsService chạy trên thread riêng) sang ScheduleRepository.
 * runBlocking chấp nhận được: update widget là tác vụ ngắn, nền của AppWidgetProvider.
 */
object WidgetData {
    private const val PREFS = "widget_state"
    private const val KEY_DAY_OFFSET = "day_offset"

    @Volatile private var repo: ScheduleRepository? = null

    fun init(context: Context) {
        if (repo == null) {
            repo = ScheduleRepository(context.applicationContext)
            // Process (ColorOS/OPPO giết nền rất nhanh) có thể chết sau khi bấm ‹ ›:
            // khôi phục offset ngày, nếu không widget sẽ vẽ lại ngày hôm nay.
            val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            WidgetState.dayOffset = prefs.getInt(KEY_DAY_OFFSET, 0)
        }
    }

    /** Lưu offset ngày đang xem ngay khi đổi (broadcast xong là process có thể bị kill). */
    fun saveDayOffset(context: Context, value: Int) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_DAY_OFFSET, value).apply()
    }

    /** Đọc cài đặt mới nhất từ DataStore vào WidgetState (mốc giờ, style). Gọi khi service onCreate/onDataSetChanged. */
    fun refreshSettings() {
        val r = repo ?: return
        runBlocking {
            WidgetState.cutoffMinute = r.cutoffMinuteFlow.first()
            WidgetState.backgroundAlpha = r.backgroundAlphaFlow.first()
            WidgetState.materialColorMode = r.materialColorModeFlow.first()
            WidgetState.materialCustomColor = r.materialCustomColorFlow.first()
            WidgetState.minimalTheme = r.minimalThemeFlow.first()
            WidgetState.glassMode = r.glassModeFlow.first()
            // DataStore có thể còn giá trị lạ từ bản cũ — rớt về MINIMAL thay vì crash service.
            WidgetState.style = runCatching { WidgetStyle.valueOf(r.widgetStyleFlow.first()) }
                .getOrDefault(WidgetStyle.MINIMAL)
        }
    }

    fun serve(day: DayOfWeek): List<Period> = runBlocking {
        repo?.periodsFor(day) ?: emptyList()
    }

    /** Sự kiện một lần của đúng ngày [date] — widget đặt chúng ở dòng đầu. */
    fun serveEvents(date: LocalDate): List<OneTimeEvent> = runBlocking {
        repo?.eventsFor(date) ?: emptyList()
    }
}

/** Trạng thái dùng chung provider: offset ngày đang xem + theme đã chọn. */
object WidgetState {
    var dayOffset: Int = 0
    var style: WidgetStyle = WidgetStyle.MINIMAL
    // Giá trị khởi đầu; đọc thật từ DataStore qua WidgetData.refreshSettings().
    var cutoffMinute: Int = 17 * 60
    var backgroundAlpha: Int = 60
    // Mặc định khớp default của ScheduleRepository flows; đọc thật qua refreshSettings().
    var materialColorMode: String = "AUTO"
    var materialCustomColor: Int = 0xFF6750A4.toInt()
    var minimalTheme: String = "WHITE"
    var glassMode: String = "CLEAR"

    fun displayDate() = displayDate(LocalDateTime.now(), cutoffMinute).plusDays(dayOffset.toLong())

    /** "Thứ Bảy 12/12" — dùng chung cho header widget. */
    fun displayTitle(): String {
        val d = displayDate()
        return d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale("vi")) + " " +
            d.format(DateTimeFormatter.ofPattern("dd/MM"))
    }
}
