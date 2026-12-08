package com.dtd.slotly.app.input

import android.app.TimePickerDialog
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.dtd.slotly.R
import com.dtd.slotly.app.data.AddResult
import com.dtd.slotly.app.data.ScheduleRepository
import com.dtd.slotly.core.BulkParseResult
import com.dtd.slotly.core.EducationLevel
import com.dtd.slotly.core.Period
import com.dtd.slotly.core.parseBulk
import androidx.lifecycle.lifecycleScope
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Màn hình nhập lịch hàng loạt: mỗi dòng "T2: Toán 7:00-7:45; Văn 8:00-8:45".
 * Chạm vào môn trong danh sách xem trước để gắn ghi chú nhanh.
 * Lưu qua ScheduleRepository.addPeriods() (validate lại trước khi ghi DB).
 */
class BulkInputActivity : AppCompatActivity() {

    private val repo by lazy { ScheduleRepository(this) }
    private val parsed = mutableListOf<Period>()
    private lateinit var list: ListView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_bulk_input)

        val input = findViewById<EditText>(R.id.input_bulk)
        val errorsView = findViewById<TextView>(R.id.text_errors)
        list = findViewById(R.id.list_preview)

        findViewById<Button>(R.id.btn_parse).setOnClickListener {
            lifecycleScope.launch {
                val firstMinute = repo.firstPeriodMinuteFlow.first()
                val result = parseBulk(input.text.toString(), firstMinute)
                parsed.clear()
                if (result.isClean) parsed.addAll(result.periods)
                errorsView.text = if (result.isClean) "" else result.errors.joinToString("\n")
                render()
            }
        }

        // Chạm chọn, không cần gõ: chọn Thứ + chế độ, chạm chip môn là tự thêm và nối giờ.
        val daySpinner = findViewById<Spinner>(R.id.spinner_day)
        val days = resources.getStringArray(R.array.bulk_days)
        daySpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, days)
        var lastDay = days[0]
        daySpinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: android.widget.AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) { lastDay = days[pos] }
            override fun onNothingSelected(p: android.widget.AdapterView<*>?) {}
        }

        var extraMode = false
        findViewById<Button>(R.id.btn_mode_extra).setOnClickListener { extraMode = true }
        findViewById<Button>(R.id.btn_mode_core).setOnClickListener { extraMode = false }

        fun appendToLastDay(item: String) {
            val lines = input.text.toString().trimEnd().lines().toMutableList()
            val li = lines.indexOfFirst { it.startsWith("$lastDay:") }
            if (li >= 0) lines[li] = "${lines[li].trimEnd()}; $item" else lines.add("$lastDay: $item")
            input.setText(lines.joinToString("\n"))
            input.setSelection(input.text.length)
        }

        fun addItem(subject: String) {
            if (!extraMode) {
                appendToLastDay(subject)
                return
            }
            // Học thêm: chọn giờ rồi mới thêm "*Môn HH:mm-HH:mm" — bắt đầu, sau đó giờ kết thúc.
            val cal = java.util.Calendar.getInstance()
            TimePickerDialog(this, { _, h1, m1 ->
                TimePickerDialog(this, { _, h2, m2 ->
                    val end = if (h2 * 60 + m2 > h1 * 60 + m1) "%d:%02d".format(h2, m2) else "%d:%02d".format(h1, m1 + 45)
                    appendToLastDay("*$subject ${"%d:%02d".format(h1, m1)}-$end")
                }, cal.get(java.util.Calendar.HOUR_OF_DAY), (cal.get(java.util.Calendar.MINUTE) + 45) % 60, true).show()
            }, cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE), true).show()
        }

        fun setBreakOnLast(mins: Int) {
            val lines = input.text.toString().trimEnd().lines().toMutableList()
            val li = lines.indexOfFirst { it.startsWith("$lastDay:") }
            if (li < 0) return
            val items = lines[li].substringAfter(':').split(',').toMutableList()
            if (items.isEmpty() || items.last().isBlank()) return
            val last = items.last().trim().replace(Regex("\\s*\\+\\d{1,3}$"), "")
            items[items.lastIndex] = "$last +$mins"
            lines[li] = "${lines[li].substringBefore(':')}: " + items.joinToString(", ")
            input.setText(lines.joinToString("\n"))
            input.setSelection(input.text.length)
        }

        findViewById<Button>(R.id.btn_break_5).setOnClickListener { setBreakOnLast(5) }
        findViewById<Button>(R.id.btn_break_10).setOnClickListener { setBreakOnLast(10) }
        findViewById<Button>(R.id.btn_break_15).setOnClickListener { setBreakOnLast(15) }

        // Chip môn có sẵn: chạm để thêm môn vào thứ đang chọn. Môn theo cấp học đã chọn.
        val chipGroup = findViewById<ChipGroup>(R.id.chip_subjects)
        lifecycleScope.launch {
            val level = EducationLevel.fromNumber(repo.educationLevelFlow.first())
            level.subjects.forEach { name ->
            val chip = Chip(this@BulkInputActivity)
            chip.text = name
            chip.isCheckable = false
            chip.setOnClickListener { addItem(name) }
            chipGroup.addView(chip)
            }
        }

        list.setOnItemClickListener { _, _, pos, _ -> askNote(pos) }

        findViewById<Button>(R.id.btn_save).setOnClickListener {
            if (parsed.isEmpty()) {
                Toast.makeText(this, R.string.bulk_nothing_to_save, Toast.LENGTH_SHORT).show()
            } else {
                lifecycleScope.launch {
                    val results = repo.addPeriods(parsed)
                    val ok = results.count { it.result == AddResult.OK }
                    val skipped = results.size - ok
                    errorsView.text = results.filter { it.result != AddResult.OK }.joinToString("\n") { it.reason }
                    Toast.makeText(
                        this@BulkInputActivity,
                        getString(R.string.bulk_saved, ok) +
                            if (skipped > 0) getString(R.string.bulk_skipped, skipped) else "",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun render() {
        list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, parsed.map { format(it) })
    }

    private fun format(p: Period): String =
        (if (p.extra) "★ " else "") + "${p.day}: ${p.subject} ${p.start}–${p.end}" + if (p.note.isNotBlank()) " — ${p.note}" else ""

    private fun askNote(pos: Int) {
        val current = parsed[pos]
        val edit = EditText(this)
        edit.setText(current.note)
        AlertDialog.Builder(this)
            .setTitle(current.subject)
            .setView(edit)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                parsed[pos] = current.copy(note = edit.text.toString().trim())
                render()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
