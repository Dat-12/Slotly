package com.dtd.slotly.app.schedule

import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.dtd.slotly.R
import com.dtd.slotly.app.data.AddResult
import com.dtd.slotly.app.data.PeriodEntity
import com.dtd.slotly.app.data.ScheduleRepository
import com.dtd.slotly.app.widget.ScheduleWidgetProvider
import com.dtd.slotly.core.Period
import com.dtd.slotly.core.isValidPeriod
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Xem toàn bộ TKB theo thứ, nhóm thành các mục ngày trong tuần (header T2…CN kèm số tiết);
 * chạm 1 tiết để sửa (môn, giờ, Học thêm) hoặc xóa.
 * Lưu qua ScheduleRepository.updatePeriod()/deleteById() rồi vẽ lại widget ngay.
 */
class ScheduleViewActivity : AppCompatActivity() {

    private val repo by lazy { ScheduleRepository(this) }
    private val fmt = DateTimeFormatter.ofPattern("H:m") // "9:5" và "09:05" đều nhận

    /** 1 dòng trong list: header ngày (entity = null) hoặc tiết. */
    private data class Row(val day: Int, val entity: PeriodEntity?)

    private var rows: List<Row> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_schedule_view)

        val list = findViewById<ListView>(R.id.list_schedule)
        list.emptyView = findViewById(R.id.text_empty)
        list.setOnItemClickListener { _, _, pos, _ -> rows.getOrNull(pos)?.entity?.let { editDialog(it) } }

        val primaryColor = android.util.TypedValue().apply {
            theme.resolveAttribute(androidx.appcompat.R.attr.colorPrimary, this, true)
        }.data

        lifecycleScope.launch {
            repo.observeAll().collectLatest { entities ->
                val days = resources.getStringArray(R.array.bulk_days)
                val built = mutableListOf<Row>()
                val counts = mutableMapOf<Int, Int>()
                var lastDay = -1
                for (e in entities) {
                    if (e.day != lastDay) {
                        built.add(Row(e.day, null))
                        lastDay = e.day
                    }
                    built.add(Row(e.day, e))
                    counts[e.day] = (counts[e.day] ?: 0) + 1
                }
                rows = built
                list.adapter = object : BaseAdapter() {
                    override fun getCount() = rows.size
                    override fun getItem(position: Int) = rows[position]
                    override fun getItemId(position: Int) = position.toLong()
                    override fun getViewTypeCount() = 2
                    override fun getItemViewType(position: Int) = if (rows[position].entity == null) 0 else 1
                    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                        val row = rows[position]
                        return if (row.entity == null) {
                            (convertView as? TextView ?: TextView(this@ScheduleViewActivity)).apply {
                                text = "${days[row.day]} · ${counts[row.day] ?: 0} tiết"
                                textSize = 14f
                                setTypeface(typeface, Typeface.BOLD)
                                setTextColor(primaryColor)
                                setPadding(paddingLeft, (32 * resources.displayMetrics.density).toInt(), paddingRight, (8 * resources.displayMetrics.density).toInt())
                            }
                        } else {
                            (convertView ?: layoutInflater.inflate(android.R.layout.simple_list_item_1, parent, false)).apply {
                                (this as TextView).text = format(row.entity, days)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun format(e: PeriodEntity, days: Array<String>): String {
        val time = "%02d:%02d–%02d:%02d".format(e.startMinute / 60, e.startMinute % 60, e.endMinute / 60, e.endMinute % 60)
        return (if (e.extra) "★ " else "") + "${days[e.day]} · $time · ${e.subject}" + if (e.note.isNotBlank()) " — ${e.note}" else ""
    }

    private fun editDialog(e: PeriodEntity) {
        val view = layoutInflater.inflate(R.layout.dialog_edit_period, null)
        val subject = view.findViewById<EditText>(R.id.et_subject)
        val start = view.findViewById<EditText>(R.id.et_start)
        val end = view.findViewById<EditText>(R.id.et_end)
        val extra = view.findViewById<CheckBox>(R.id.cb_extra)
        subject.setText(e.subject)
        start.setText("%02d:%02d".format(e.startMinute / 60, e.startMinute % 60))
        end.setText("%02d:%02d".format(e.endMinute / 60, e.endMinute % 60))
        extra.isChecked = e.extra

        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.schedule_edit_title)
            .setView(view)
            .setPositiveButton(R.string.schedule_save, null)
            .setNegativeButton(android.R.string.cancel, null)
            .setNeutralButton(R.string.schedule_delete, null)
            .create()
        // Chặn auto-dismiss để giờ sai thì dialog vẫn mở, người dùng sửa tiếp.
        dialog.setOnShowListener {
            // Không dismiss ngay khi bấm Lưu: đợi kết quả repo — nếu lỗi (trùng tiết...) dialog vẫn mở để sửa tiếp.
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { trySave(e, subject, start, end, extra, dialog) }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                AlertDialog.Builder(this)
                    .setMessage(R.string.schedule_confirm_delete)
                    .setPositiveButton(R.string.schedule_delete) { _, _ ->
                        lifecycleScope.launch {
                            repo.deleteById(e.id)
                            ScheduleWidgetProvider.refreshAll(this@ScheduleViewActivity)
                            Toast.makeText(this@ScheduleViewActivity, R.string.schedule_deleted, Toast.LENGTH_SHORT).show()
                        }
                        dialog.dismiss()
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
        }
        dialog.show()
    }

    private fun trySave(e: PeriodEntity, subject: EditText, start: EditText, end: EditText, extra: CheckBox, dialog: AlertDialog) {
        if (subject.text.toString().trim().isEmpty()) {
            Toast.makeText(this, R.string.schedule_empty_subject, Toast.LENGTH_SHORT).show()
            return
        }
        val s = try { LocalTime.parse(start.text.toString().trim(), fmt) } catch (_: Exception) { null }
        val en = try { LocalTime.parse(end.text.toString().trim(), fmt) } catch (_: Exception) { null }
        if (s == null || en == null) {
            Toast.makeText(this, R.string.schedule_invalid_time, Toast.LENGTH_SHORT).show()
            return
        }
        val period = Period(java.time.DayOfWeek.of(e.day + 1), s, en, subject.text.toString().trim(), note = e.note, extra = extra.isChecked)
        if (!isValidPeriod(period)) {
            Toast.makeText(this, R.string.schedule_invalid_range, Toast.LENGTH_SHORT).show()
            return
        }
        lifecycleScope.launch {
            val outcome = repo.updatePeriod(e.id, period)
            if (outcome.result == AddResult.OK) {
                ScheduleWidgetProvider.refreshAll(this@ScheduleViewActivity)
                Toast.makeText(this@ScheduleViewActivity, R.string.schedule_saved, Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            } else {
                Toast.makeText(this@ScheduleViewActivity, outcome.reason, Toast.LENGTH_LONG).show()
            }
        }
    }
}
