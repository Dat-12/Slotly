package com.dtd.slotly.app.event

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.dtd.slotly.R
import com.dtd.slotly.app.data.EventEntry
import com.dtd.slotly.app.data.ScheduleRepository
import com.dtd.slotly.app.widget.ScheduleWidgetProvider
import com.dtd.slotly.app.widget.WidgetScheduler
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Thêm/xoá sự kiện một lần: hiện ở dòng đầu widget đúng ngày, qua ngày tự mất. */
class OneTimeEventActivity : AppCompatActivity() {

    private val repo by lazy { ScheduleRepository(this) }
    private val dayFmt = DateTimeFormatter.ofPattern("dd/MM")
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

    private var date: LocalDate = LocalDate.now()
    private var time: LocalTime = LocalTime.now().withSecond(0).withNano(0)
    private lateinit var adapter: EventAdapter

    private lateinit var btnDate: Button
    private lateinit var btnTime: Button
    private lateinit var chkTime: CheckBox

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_one_time_event)

        btnDate = findViewById(R.id.btn_event_date)
        btnTime = findViewById(R.id.btn_event_time)
        chkTime = findViewById(R.id.chk_event_time)
        val input = findViewById<EditText>(R.id.input_event_title)
        val list = findViewById<ListView>(R.id.list_events)
        val empty = findViewById<TextView>(R.id.text_event_empty)

        btnDate.setOnClickListener {
            DatePickerDialog(this, { _, y, m, d ->
                date = LocalDate.of(y, m + 1, d)
                renderPickers()
            }, date.year, date.monthValue - 1, date.dayOfMonth).show()
        }

        chkTime.setOnCheckedChangeListener { _, checked ->
            btnTime.isEnabled = checked
            renderPickers()
        }

        btnTime.setOnClickListener {
            TimePickerDialog(this, { _, h, min ->
                time = LocalTime.of(h, min)
                renderPickers()
            }, time.hour, time.minute, true).show()
        }

        adapter = EventAdapter(this) { id ->
            lifecycleScope.launch {
                repo.deleteEvent(id)
                refreshWidget()
            }
        }
        list.adapter = adapter

        findViewById<Button>(R.id.btn_event_add).setOnClickListener {
            val title = input.text.toString().trim()
            if (title.isEmpty()) {
                Toast.makeText(this, R.string.event_name_required, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            lifecycleScope.launch {
                repo.addEvent(title, date, if (chkTime.isChecked) time else null)
                input.setText("")
                Toast.makeText(this@OneTimeEventActivity, R.string.event_added, Toast.LENGTH_SHORT).show()
                refreshWidget()
            }
        }

        lifecycleScope.launch {
            repo.observeEventsFrom(LocalDate.now()).collect { entries ->
                adapter.setItems(entries)
                empty.visibility = if (entries.isEmpty()) View.VISIBLE else View.GONE
            }
        }

        renderPickers()
    }

    private fun renderPickers() {
        btnDate.text = date.format(dayFmt)
        btnTime.text = if (chkTime.isChecked) time.format(timeFmt) else getString(R.string.event_time_off)
    }

    /** Widget vẽ lại ngay để sự kiện mới nằm ở dòng đầu. */
    private fun refreshWidget() {
        ScheduleWidgetProvider.refreshAll(this)
        WidgetScheduler.scheduleFromSettings(this)
    }

    /** Danh sách sự kiện sắp tới + nút ✕. */
    private class EventAdapter(
        private val context: Context,
        private val onDelete: (Long) -> Unit,
    ) : BaseAdapter() {

        private val dayFmt = DateTimeFormatter.ofPattern("dd/MM")
        private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
        private var items: List<EventEntry> = emptyList()

        fun setItems(list: List<EventEntry>) {
            items = list
            notifyDataSetChanged()
        }

        override fun getCount() = items.size
        override fun getItem(position: Int) = items[position]
        override fun getItemId(position: Int) = items[position].id

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val view = convertView ?: LayoutInflater.from(context).inflate(R.layout.item_event_row, parent, false)
            val entry = items[position]
            val whenText = entry.event.date.format(dayFmt) + " · " +
                (entry.event.start?.format(timeFmt) ?: context.getString(R.string.event_time_off))
            view.findViewById<TextView>(R.id.item_event_title).text = entry.event.title
            view.findViewById<TextView>(R.id.item_event_when).text = whenText
            view.findViewById<View>(R.id.item_event_delete).setOnClickListener { onDelete(entry.id) }
            return view
        }
    }
}
