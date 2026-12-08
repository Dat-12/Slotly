package com.dtd.slotly.app.widget

import android.content.Context
import com.dtd.slotly.app.data.ScheduleRepository
import com.dtd.slotly.core.Period
import java.time.DayOfWeek
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Cầu từ widget (RemoteViewsService chạy trên thread riêng) sang ScheduleRepository.
 * runBlocking chấp nhận được: update widget là tác vụ ngắn, nền của AppWidgetProvider.
 */
object WidgetData {
    @Volatile private var repo: ScheduleRepository? = null

    fun init(context: Context) {
        if (repo == null) repo = ScheduleRepository(context.applicationContext)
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
