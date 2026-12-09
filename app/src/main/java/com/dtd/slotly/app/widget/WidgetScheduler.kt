package com.dtd.slotly.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.dtd.slotly.app.data.ScheduleRepository
import com.dtd.slotly.core.isValidCutoff
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Bộ hẹn giờ cập nhật widget khi qua mốc chuyển ngày (QA plan nhóm D).
 * - Đặt alarm đúng thời điểm mốc kế tiếp (dùng giờ hệ thống hiện tại → tự đúng khi đổi múi giờ).
 * - Nhận lại sau reboot / đổi múi giờ / đổi giờ hệ thống (tự đặt lại alarm).
 * - Khi mốc đổi trong DataStore, màn cài đặt gọi [schedule] lại (case A9).
 */
object WidgetScheduler {
    const val ACTION_CUTOVER = "com.dtd.slotly.CUTOVER"
    private const val REQUEST_CUTOVER = 100

    /** Đặt alarm cho lần qua mốc kế tiếp với [cutoffMinute] (0..1439; 0 = không có alarm). */
    fun schedule(context: Context, cutoffMinute: Int) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pendingIntent(context)
        am.cancel(pi)
        if (!isValidCutoff(cutoffMinute) || cutoffMinute == 0) return

        val now = LocalDateTime.now()
        val cut = LocalTime.of(cutoffMinute / 60, cutoffMinute % 60)
        val next = if (now.toLocalTime().isBefore(cut)) now.toLocalDate().atTime(cut)
        else now.toLocalDate().plusDays(1).atTime(cut)
        val triggerAt = next.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

        val allowExact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        if (allowExact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        else am.setWindow(AlarmManager.RTC_WAKEUP, triggerAt, 60_000L, pi)
    }

    /** Đọc mốc từ DataStore rồi đặt alarm — dùng lúc mở app / cài đặt đổi mốc. */
    fun scheduleFromSettings(context: Context) {
        val minute = runBlocking { ScheduleRepository(context).cutoffMinuteFlow.first() }
        schedule(context, minute)
    }

    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, REQUEST_CUTOVER,
        Intent(context, CutoverReceiver::class.java).setAction(ACTION_CUTOVER),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/**
 * Nhận alarm qua mốc: về ngày tự động (chốt của Gemini — case C1), vẽ lại toàn bộ widget,
 * rồi đặt alarm cho mốc kế tiếp.
 */
class CutoverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        try {
            when (intent.action) {
                WidgetScheduler.ACTION_CUTOVER, Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED -> {
                    WidgetState.dayOffset = 0
                    WidgetData.saveDayOffset(context, 0)
                    WidgetState.page = 0
                    WidgetData.savePage(context, 0)
                    ScheduleWidgetProvider.refreshAll(context)
                    WidgetScheduler.scheduleFromSettings(context)
                }
            }
        } finally {
            result.finish()
        }
    }
}
