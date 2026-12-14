package com.dtd.slotly.app

import android.content.Intent
import android.net.Uri
import androidx.appcompat.app.AppCompatDelegate
import com.dtd.slotly.R
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.dtd.slotly.app.data.ScheduleRepository
import com.dtd.slotly.app.event.OneTimeEventActivity
import com.dtd.slotly.app.input.BulkInputActivity
import com.dtd.slotly.app.schedule.ScheduleViewActivity
import com.dtd.slotly.app.widget.WidgetScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Entry point: menu chính dạng danh sách M3 (sửa TKB, nhập lịch, giao diện, cài đặt). */
class MainActivity : AppCompatActivity() {

    private val repo by lazy { ScheduleRepository(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Áp chế độ sáng/tối đã lưu (SYSTEM/LIGHT/DARK) ngay khi mở app.
        lifecycleScope.launch { applyThemeMode(repo.themeModeFlow.first()) }

        findViewById<LinearLayout>(R.id.row_view_schedule).setOnClickListener {
            startActivity(Intent(this, ScheduleViewActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.row_bulk_input).setOnClickListener {
            startActivity(Intent(this, BulkInputActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.row_events).setOnClickListener {
            startActivity(Intent(this, OneTimeEventActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.row_theme).setOnClickListener { showThemeDialog() }
        findViewById<LinearLayout>(R.id.row_settings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        // Đồng bộ alarm với mốc hiện tại khi mở app (màn cài đặt đổi mốc gọi lại WidgetScheduler.schedule).
        WidgetScheduler.scheduleFromSettings(this)

        findViewById<LinearLayout>(R.id.row_update).setOnClickListener { checkUpdate(manual = true) }
        // Tự check 1 lần lúc mở app; bản người dùng đã chọn "Không hiển thị lại" thì bỏ qua.
        checkUpdate(manual = false)
    }

    /** Hỏi GitHub bản mới. manual = chạm "Kiểm tra cập nhật": luôn báo kết quả, kể cả đã mới nhất. */
    private fun checkUpdate(manual: Boolean) {
        lifecycleScope.launch {
            val release = UpdateChecker.newerRelease(this@MainActivity)
            if (isFinishing) return@launch
            if (release == null) {
                if (manual) Toast.makeText(this@MainActivity, R.string.update_latest, Toast.LENGTH_SHORT).show()
                return@launch
            }
            val skipped = if (manual) "" else repo.skippedUpdateVersionFlow.first()
            if (release.tag == skipped) return@launch
            AlertDialog.Builder(this@MainActivity)
                .setTitle(getString(R.string.update_available_title, release.tag))
                .setMessage(getString(R.string.update_message, release.current))
                .setPositiveButton(R.string.update_download) { _, _ ->
                    Updater.downloadAndInstall(this@MainActivity, release.apkUrl, release.tag)
                }
                .setNeutralButton(R.string.update_skip) { _, _ ->
                    lifecycleScope.launch { repo.setSkippedUpdateVersion(release.tag) }
                }
                .setNegativeButton(R.string.update_later, null)
                .show()
        }
    }

    private fun showThemeDialog() {
        val labels = arrayOf(
            getString(R.string.theme_system),
            getString(R.string.theme_light),
            getString(R.string.theme_dark),
        )
        lifecycleScope.launch {
            val checked = when (repo.themeModeFlow.first()) {
                "LIGHT" -> 1
                "DARK" -> 2
                else -> 0
            }
            AlertDialog.Builder(this@MainActivity)
                .setTitle(R.string.menu_theme)
                .setSingleChoiceItems(labels, checked) { dlg, i ->
                    dlg.dismiss()
                    val mode = when (i) { 1 -> "LIGHT"; 2 -> "DARK"; else -> "SYSTEM" }
                    lifecycleScope.launch {
                        repo.setThemeMode(mode)
                        applyThemeMode(mode)
                    }
                }
                .show()
        }
    }

    private fun applyThemeMode(mode: String) {
        AppCompatDelegate.setDefaultNightMode(
            when (mode) {
                "LIGHT" -> AppCompatDelegate.MODE_NIGHT_NO
                "DARK" -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        )
    }
}
