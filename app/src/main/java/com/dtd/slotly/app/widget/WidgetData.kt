package com.dtd.slotly.app.widget

import android.content.Context
import com.dtd.slotly.app.data.ScheduleRepository
import com.dtd.slotly.core.Period
import com.dtd.slotly.core.displayDate
import java.time.DayOfWeek
import java.time.LocalDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Cầu từ widget (RemoteViewsService chạy trên thread riêng) sang ScheduleRepository.
 * runBlocking chấp nhận được: update widget là tác vụ ngắn, nền của AppWidgetProvider.
 */
object WidgetData {
    private const val PREFS = "widget_state"
    private const val KEY_DAY_OFFSET = "day_offset"
    private const val KEY_PAGE = "page"

    @Volatile private var repo: ScheduleRepository? = null

    fun init(context: Context) {
        if (repo == null) {
            repo = ScheduleRepository(context.applicationContext)
            // Process (ColorOS/OPPO giết nền rất nhanh) có thể chết sau khi bấm ‹ ›:
            // khôi phục offset ngày + trang đang xem, nếu không widget sẽ vẽ lại ngày hôm nay.
            val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            WidgetState.dayOffset = prefs.getInt(KEY_DAY_OFFSET, 0)
            WidgetState.page = prefs.getInt(KEY_PAGE, 0)
        }
    }

    /** Lưu offset ngày đang xem ngay khi đổi (broadcast xong là process có thể bị kill). */
    fun saveDayOffset(context: Context, value: Int) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_DAY_OFFSET, value).apply()
    }

    /** Lưu trang TKB đang xem (nhiều trang khi TKB dài hơn widget). */
    fun savePage(context: Context, value: Int) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_PAGE, value).apply()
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
            // DataStore có thể còn giá trị lạ từ bản cũ — rớt về MINIMAL thay vì crash service.
            WidgetState.style = runCatching { WidgetStyle.valueOf(r.widgetStyleFlow.first()) }
                .getOrDefault(WidgetStyle.MINIMAL)
        }
    }

    fun serve(day: DayOfWeek): List<Period> = runBlocking {
        repo?.periodsFor(day) ?: emptyList()
    }
}

/** Trạng thái dùng chung provider: offset ngày đang xem + theme đã chọn. */
object WidgetState {
    var dayOffset: Int = 0
    var page: Int = 0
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
