package com.dtd.slotly.app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.dtd.slotly.core.OneTimeEvent
import com.dtd.slotly.core.Period
import com.dtd.slotly.core.isValidPeriod
import com.dtd.slotly.core.validateNoOverlap
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

private val Context.dataStore by preferencesDataStore(name = "settings")

enum class AddResult { OK, INVALID, OVERLAP }

/** Kết quả thêm 1 tiết kèm lý do đọc được cho UI. */
data class AddOutcome(val result: AddResult, val reason: String = "")

/** Sự kiện một lần kèm id DB — màn danh sách cần id để xoá. */
data class EventEntry(val id: Long, val event: OneTimeEvent)

/**
 * Cổng dữ liệu duy nhất cho app + widget: mọi đọc/ghi lịch và cài đặt đi qua đây.
 * Luôn validate trước khi ghi (BUG-1/BUG-2 của QA plan): tiết không hợp lệ hoặc
 * chồng lấn (kể cả qua nửa đêm) bị chặn ở tầng này.
 */
class ScheduleRepository(private val context: Context) {
    private val dao = AppDatabase.get(context).periodDao()
    private val eventDao = AppDatabase.get(context).eventDao()

    // ---------- Lịch học ----------

    fun observeDay(day: DayOfWeek): Flow<List<Period>> =
        dao.observeDay(day.ordinal).map { list -> list.map { it.toPeriod() } }

    suspend fun periodsFor(day: DayOfWeek): List<Period> = dao.all().filter { it.day == day.ordinal }.map { it.toPeriod() }

    suspend fun addPeriod(period: com.dtd.slotly.core.Period): AddOutcome {
        val day = period.day.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale("vi"))
        if (!isValidPeriod(period)) {
            return AddOutcome(AddResult.INVALID, "Giờ kết thúc phải sau giờ bắt đầu (trừ tiết qua nửa đêm từ 12:00 trưa)")
        }
        val conflict = periodsFor(period.day).firstOrNull { !validateNoOverlap(listOf(it), period) }
        if (conflict != null) {
            val fmt = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
            return AddOutcome(
                AddResult.OVERLAP,
                "Trùng tiết ${conflict.subject} ($day ${conflict.start.format(fmt)}–${conflict.end.format(fmt)})",
            )
        }
        dao.insert(PeriodEntity.from(period))
        return AddOutcome(AddResult.OK)
    }

    /** Nhập hàng loạt: mỗi tiết được so với DB + các tiết trước đó trong đợt nhập này. */
    suspend fun addPeriods(periods: List<com.dtd.slotly.core.Period>): List<AddOutcome> =
        periods.map { addPeriod(it) }

    suspend fun updateNote(id: Long, note: String) = dao.updateNote(id, note.trim())

    /** Sửa 1 tiết theo id: validate + kiểm tra chồng lấn (trừ chính tiết này) rồi ghi DB. */
    suspend fun updatePeriod(id: Long, period: com.dtd.slotly.core.Period): AddOutcome {
        val day = period.day.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale("vi"))
        if (!isValidPeriod(period)) {
            return AddOutcome(AddResult.INVALID, "Giờ kết thúc phải sau giờ bắt đầu (trừ tiết qua nửa đêm từ 12:00 trưa)")
        }
        val conflict = entitiesFor(period.day).firstOrNull { it.id != id && !validateNoOverlap(listOf(it.toPeriod()), period) }
        if (conflict != null) {
            val day = period.day.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale("vi"))
            val fmt = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
            val cs = java.time.LocalTime.ofSecondOfDay(conflict.startMinute * 60L).format(fmt)
            val ce = java.time.LocalTime.ofSecondOfDay(conflict.endMinute * 60L).format(fmt)
            return AddOutcome(
                AddResult.OVERLAP,
                "Trùng tiết ${conflict.subject} ($day $cs–$ce)",
            )
        }
        dao.update(PeriodEntity.from(period).copy(id = id))
        return AddOutcome(AddResult.OK)
    }

    suspend fun deleteById(id: Long) = dao.deleteById(id)

    fun observeAll(): Flow<List<PeriodEntity>> = dao.observeAll()

    suspend fun delete(entity: PeriodEntity) = dao.delete(entity)

    /** Xóa sạch TKB (nút "Xóa hết" ở Xem & sửa TKB — UI phải hỏi xác nhận trước khi gọi). */
    suspend fun clearAll() = dao.clearAll()

    suspend fun entitiesFor(day: DayOfWeek): List<PeriodEntity> = dao.all().filter { it.day == day.ordinal }

    // ---------- Sự kiện một lần ----------

    suspend fun addEvent(title: String, date: LocalDate, start: LocalTime?): Long =
        eventDao.insert(EventEntity.from(OneTimeEvent(title.trim(), date, start)))

    suspend fun deleteEvent(id: Long) = eventDao.deleteById(id)

    /** Sự kiện của 1 ngày, đã sắp xếp + lọc theo đúng ngày — widget dùng bản blocking này. */
    fun eventsFor(date: LocalDate): List<OneTimeEvent> = runBlocking {
        eventDao.byDate(date.toString()).map { it.toEvent() }
    }

    /** Màn danh sách: sự kiện từ hôm nay trở đi, kèm id để xoá. */
    fun observeEventsFrom(date: LocalDate): Flow<List<EventEntry>> =
        eventDao.observeFrom(date.toString()).map { list ->
            list.map { EventEntry(it.id, it.toEvent()) }
        }

    // ---------- Cài đặt (DataStore) ----------

    val cutoffMinute = intPreferencesKey("cutoff_minute")          // mốc chuyển ngày, 17:00 = 1020
    val firstPeriodMinute = intPreferencesKey("first_period_minute") // giờ tiết 1 gợi ý, 07:00 = 420
    val widgetStyle = stringPreferencesKey("widget_style")         // GLASS / MATERIAL_YOU / MINIMAL
    val backgroundAlpha = intPreferencesKey("background_alpha")    // 0..100
    val materialColorMode = stringPreferencesKey("material_color_mode") // AUTO / CUSTOM
    val materialCustomColor = intPreferencesKey("material_custom_color") // ARGB, dùng khi mode = CUSTOM
    val minimalTheme = stringPreferencesKey("minimal_theme")       // WHITE / BLACK
    val glassMode = stringPreferencesKey("glass_mode")             // CLEAR / FROSTED / SOFT
    val educationLevel = intPreferencesKey("education_level")      // 1 / 2 / 3
    val themeMode = stringPreferencesKey("theme_mode")             // SYSTEM / LIGHT / DARK
    val skippedUpdateVersion = stringPreferencesKey("skipped_update_version") // tag người dùng chọn "Không hiển thị lại"

    val cutoffMinuteFlow: Flow<Int> = context.dataStore.data.map { it[cutoffMinute] ?: 1020 }
    val firstPeriodMinuteFlow: Flow<Int> = context.dataStore.data.map { it[firstPeriodMinute] ?: 420 }
    val widgetStyleFlow: Flow<String> = context.dataStore.data.map { it[widgetStyle] ?: "GLASS" }
    val backgroundAlphaFlow: Flow<Int> = context.dataStore.data.map { it[backgroundAlpha] ?: 60 }
    val materialColorModeFlow: Flow<String> = context.dataStore.data.map { it[materialColorMode] ?: "AUTO" }
    val materialCustomColorFlow: Flow<Int> = context.dataStore.data.map { it[materialCustomColor] ?: 0xFF6750A4.toInt() }
    val minimalThemeFlow: Flow<String> = context.dataStore.data.map { it[minimalTheme] ?: "WHITE" }
    val glassModeFlow: Flow<String> = context.dataStore.data.map { it[glassMode] ?: "CLEAR" }
    val educationLevelFlow: Flow<Int> = context.dataStore.data.map { it[educationLevel] ?: 3 }
    val themeModeFlow: Flow<String> = context.dataStore.data.map { it[themeMode] ?: "SYSTEM" }
    val skippedUpdateVersionFlow: Flow<String> = context.dataStore.data.map { it[skippedUpdateVersion] ?: "" }

    suspend fun setCutoffMinute(minute: Int) { context.dataStore.edit { it[cutoffMinute] = minute } }
    suspend fun setFirstPeriodMinute(minute: Int) { context.dataStore.edit { it[firstPeriodMinute] = minute } }
    suspend fun setWidgetStyle(style: String) { context.dataStore.edit { it[widgetStyle] = style } }
    suspend fun setBackgroundAlpha(alpha: Int) { context.dataStore.edit { it[backgroundAlpha] = alpha } }
    suspend fun setMaterialColorMode(mode: String) { context.dataStore.edit { it[materialColorMode] = mode } }
    suspend fun setMaterialCustomColor(color: Int) { context.dataStore.edit { it[materialCustomColor] = color } }
    suspend fun setMinimalTheme(theme: String) { context.dataStore.edit { it[minimalTheme] = theme } }
    suspend fun setGlassMode(mode: String) { context.dataStore.edit { it[glassMode] = mode } }
    suspend fun setEducationLevel(level: Int) { context.dataStore.edit { it[educationLevel] = level.coerceIn(1, 3) } }
    suspend fun setThemeMode(mode: String) { context.dataStore.edit { it[themeMode] = mode } }
    suspend fun setSkippedUpdateVersion(tag: String) { context.dataStore.edit { it[skippedUpdateVersion] = tag } }
}
