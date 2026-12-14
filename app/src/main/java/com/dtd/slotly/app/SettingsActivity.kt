package com.dtd.slotly.app

import android.app.TimePickerDialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.CheckBox
import android.widget.RadioButton
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.dtd.slotly.R
import com.dtd.slotly.app.data.ScheduleRepository
import com.dtd.slotly.app.ui.ColorWheelView
import com.dtd.slotly.app.widget.ScheduleWidgetProvider
import com.dtd.slotly.app.widget.WidgetScheduler
import com.dtd.slotly.app.widget.WidgetStyle
import com.dtd.slotly.app.widget.WidgetTheme
import com.dtd.slotly.core.PeriodStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Màn cài đặt: mốc chuyển ngày, giờ tiết 1 gợi ý, kiểu widget, độ mờ nền.
 * Đổi mốc xong gọi WidgetScheduler.schedule lại ngay (case A9); đổi kiểu/độ mờ thì vẽ lại widget.
 */
class SettingsActivity : AppCompatActivity() {

    private val repo by lazy { ScheduleRepository(this) }

    private lateinit var colorWheel: ColorWheelView
    private lateinit var seekBrightness: SeekBar
    private lateinit var colorPreview: View
    private lateinit var textColorHex: TextView
    private lateinit var materialPicker: View

    private var currentStyle = WidgetStyle.GLASS

    // true lúc nạp cài đặt: listener bị bắn do set programmatic, không được ghi DataStore.
    private var binding = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        colorWheel = findViewById(R.id.color_wheel)
        seekBrightness = findViewById(R.id.seek_brightness)
        colorPreview = findViewById(R.id.color_preview)
        textColorHex = findViewById(R.id.text_color_hex)
        materialPicker = findViewById(R.id.material_picker)

        val cutoffSummary = findViewById<TextView>(R.id.text_cutoff)
        val firstSummary = findViewById<TextView>(R.id.text_first_period)
        val alphaLabel = findViewById<TextView>(R.id.text_alpha)
        // Giá trị mặc định hiện ngay để không có khoảng trống trước khi DataStore trả kết quả.
        firstSummary.text = getString(R.string.settings_first_value, "07:00")

        fun hhmm(minute: Int) = String.format(Locale.US, "%02d:%02d", minute / 60, minute % 60)

        // Cấp học: quyết định danh sách môn gợi ý khi nhập lịch (chip môn theo cấp).
        mapOf(
            R.id.radio_cap1 to 1,
            R.id.radio_cap2 to 2,
            R.id.radio_cap3 to 3,
        ).forEach { (id, level) ->
            findViewById<RadioButton>(id).setOnCheckedChangeListener { _, checked ->
                if (checked && !binding) lifecycleScope.launch { repo.setEducationLevel(level) }
            }
        }

        findViewById<TextView>(R.id.btn_pick_cutoff).setOnClickListener {
            lifecycleScope.launch {
                val cur = repo.cutoffMinuteFlow.first()
                TimePickerDialog(this@SettingsActivity, { _, h, m ->
                    val minute = h * 60 + m
                    lifecycleScope.launch {
                        repo.setCutoffMinute(minute)
                        WidgetScheduler.schedule(this@SettingsActivity, minute)
                        cutoffSummary.text = getString(R.string.settings_cutoff_value, hhmm(minute))
                    }
                }, cur / 60, cur % 60, true).show()
            }
        }

        findViewById<TextView>(R.id.btn_pick_first).setOnClickListener {
            lifecycleScope.launch {
                val cur = repo.firstPeriodMinuteFlow.first()
                TimePickerDialog(this@SettingsActivity, { _, h, m ->
                    val minute = h * 60 + m
                    lifecycleScope.launch {
                        repo.setFirstPeriodMinute(minute)
                        firstSummary.text = getString(R.string.settings_first_value, hhmm(minute))
                    }
                }, cur / 60, cur % 60, true).show()
            }
        }

        mapOf(
            R.id.radio_glass to WidgetStyle.GLASS,
            R.id.radio_material to WidgetStyle.MATERIAL_YOU,
            R.id.radio_minimal to WidgetStyle.MINIMAL,
        ).forEach { (id, style) ->
            findViewById<RadioButton>(id).setOnCheckedChangeListener { _, checked ->
                if (checked && !binding) lifecycleScope.launch {
                    repo.setWidgetStyle(style.name)
                    applyStyleSections(style)
                    renderPreview(style)
                    ScheduleWidgetProvider.refreshAll(this@SettingsActivity)
                }
            }
        }

        findViewById<SeekBar>(R.id.seek_alpha).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                alphaLabel.text = getString(R.string.settings_alpha_value, value)
                if (fromUser) applyPreviewAlpha(bar.rootView.findViewById(R.id.preview_root), value)
            }

            override fun onStartTrackingTouch(bar: SeekBar) {}

            // Lưu khi thả tay để khỏi ghi DataStore liên tục lúc kéo.
            override fun onStopTrackingTouch(bar: SeekBar) {
                if (binding) return
                lifecycleScope.launch {
                    repo.setBackgroundAlpha(bar.progress)
                    ScheduleWidgetProvider.refreshAll(this@SettingsActivity)
                    Toast.makeText(this@SettingsActivity, R.string.settings_saved, Toast.LENGTH_SHORT).show()
                }
            }
        })

        // Màu Material You: AUTO / CUSTOM. CUSTOM hiện bảng chọn màu tròn ngay bên dưới.
        val materialAuto = findViewById<RadioButton>(R.id.radio_material_auto)
        val materialCustom = findViewById<RadioButton>(R.id.radio_material_custom)
        materialAuto.setOnCheckedChangeListener { _, checked ->
            if (!checked || binding) return@setOnCheckedChangeListener
            updateMaterialPicker()
            lifecycleScope.launch {
                repo.setMaterialColorMode("AUTO")
                renderPreview(WidgetStyle.MATERIAL_YOU)
                ScheduleWidgetProvider.refreshAll(this@SettingsActivity)
            }
        }
        materialCustom.setOnCheckedChangeListener { _, checked ->
            if (!checked || binding) return@setOnCheckedChangeListener
            updateMaterialPicker()
            lifecycleScope.launch {
                repo.setMaterialColorMode("CUSTOM")
                renderPreview(WidgetStyle.MATERIAL_YOU)
                ScheduleWidgetProvider.refreshAll(this@SettingsActivity)
            }
        }

        // Bảng chọn màu tròn: đang kéo thì cập nhật preview, thả tay / thả thanh sáng mới lưu.
        colorWheel.onChanging = { color -> if (!binding) updateColorUi(color) }
        colorWheel.onPicked = { if (!binding) savePickedColor() }
        seekBrightness.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                if (fromUser && !binding) updateColorUi(pickedColor())
            }

            override fun onStartTrackingTouch(bar: SeekBar) {}

            override fun onStopTrackingTouch(bar: SeekBar) {
                if (!binding) savePickedColor()
            }
        })

        // Glass: Transparent (như cũ) / Frosted (kính mờ) / Soft (liquid glass).
        mapOf(
            R.id.radio_glass_clear to "CLEAR",
            R.id.radio_glass_frosted to "FROSTED",
            R.id.radio_glass_soft to "SOFT",
        ).forEach { (id, mode) ->
            findViewById<RadioButton>(id).setOnCheckedChangeListener { _, checked ->
                if (checked && !binding) lifecycleScope.launch {
                    repo.setGlassMode(mode)
                    renderPreview(WidgetStyle.GLASS)
                    ScheduleWidgetProvider.refreshAll(this@SettingsActivity)
                }
            }
        }

        // Minimal: nền trắng / đen.
        mapOf(
            R.id.radio_minimal_white to "WHITE",
            R.id.radio_minimal_black to "BLACK",
        ).forEach { (id, themeName) ->
            findViewById<RadioButton>(id).setOnCheckedChangeListener { _, checked ->
                if (checked && !binding) lifecycleScope.launch {
                    repo.setMinimalTheme(themeName)
                    renderPreview(WidgetStyle.MINIMAL)
                    ScheduleWidgetProvider.refreshAll(this@SettingsActivity)
                }
            }
        }

        lifecycleScope.launch {
            (when (repo.educationLevelFlow.first()) {
                1 -> R.id.radio_cap1
                2 -> R.id.radio_cap2
                else -> R.id.radio_cap3
            }).let { findViewById<RadioButton>(it).isChecked = true }

            val cutoff = repo.cutoffMinuteFlow.first()
            val first = repo.firstPeriodMinuteFlow.first()
            cutoffSummary.text = getString(R.string.settings_cutoff_value, hhmm(cutoff))
            firstSummary.text = getString(R.string.settings_first_value, hhmm(first))

            currentStyle = runCatching { WidgetStyle.valueOf(repo.widgetStyleFlow.first()) }
                .getOrDefault(WidgetStyle.MINIMAL)
            (when (currentStyle) {
                WidgetStyle.MATERIAL_YOU -> R.id.radio_material
                WidgetStyle.MINIMAL -> R.id.radio_minimal
                else -> R.id.radio_glass
            }).let { findViewById<RadioButton>(it).isChecked = true }
            applyStyleSections(currentStyle)

            val alpha = repo.backgroundAlphaFlow.first()
            findViewById<SeekBar>(R.id.seek_alpha).progress = alpha
            alphaLabel.text = getString(R.string.settings_alpha_value, alpha)

            val mode = repo.materialColorModeFlow.first()
            (if (mode == "CUSTOM") materialCustom else materialAuto).isChecked = true

            val customColor = repo.materialCustomColorFlow.first()
            colorWheel.setHueSat(customColor)
            val hsv = FloatArray(3)
            Color.colorToHSV(customColor, hsv)
            seekBrightness.progress = (hsv[2] * 100).toInt().coerceIn(0, 100)
            updateColorUi(customColor)
            updateMaterialPicker()

            (if (repo.minimalThemeFlow.first() == "BLACK") R.id.radio_minimal_black else R.id.radio_minimal_white)
                .let { findViewById<RadioButton>(it).isChecked = true }

            (when (repo.glassModeFlow.first()) {
                "FROSTED" -> R.id.radio_glass_frosted
                "SOFT" -> R.id.radio_glass_soft
                else -> R.id.radio_glass_clear
            }).let { findViewById<RadioButton>(it).isChecked = true }

            renderPreview(currentStyle)
            binding = false
        }
    }

    /** Tùy chọn màu chỉ hiện đúng kiểu widget đang chọn: Material You → màu M3, Minimal → trắng/đen, Glass → trong/mờ. */
    private fun applyStyleSections(style: WidgetStyle) {
        currentStyle = style
        val show = { id: Int, visible: Boolean ->
            findViewById<View>(id).visibility = if (visible) View.VISIBLE else View.GONE
        }
        show(R.id.label_material_color, style == WidgetStyle.MATERIAL_YOU)
        show(R.id.group_material_color, style == WidgetStyle.MATERIAL_YOU)
        show(R.id.label_minimal_theme, style == WidgetStyle.MINIMAL)
        show(R.id.group_minimal_theme, style == WidgetStyle.MINIMAL)
        show(R.id.label_glass_mode, style == WidgetStyle.GLASS)
        show(R.id.group_glass_mode, style == WidgetStyle.GLASS)
        updateMaterialPicker()
    }

    /** Bảng chọn màu chỉ mở khi style = Material You và mode = Tùy chỉnh. */
    private fun updateMaterialPicker() {
        val custom = findViewById<RadioButton>(R.id.radio_material_custom).isChecked
        materialPicker.visibility =
            if (currentStyle == WidgetStyle.MATERIAL_YOU && custom) View.VISIBLE else View.GONE
    }

    /** Màu cuối cùng = hue/sat từ bánh xe + độ sáng từ SeekBar. */
    private fun pickedColor(): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(colorWheel.hueSatColor(), hsv)
        hsv[2] = seekBrightness.progress / 100f
        return Color.HSVToColor(hsv)
    }

    private fun updateColorUi(color: Int) {
        val density = resources.displayMetrics.density
        val gd = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
            setStroke((2 * density).toInt(), Color.argb(90, 0, 0, 0))
        }
        colorPreview.background = gd
        textColorHex.text = String.format(Locale.US, "#%06X", color and 0xFFFFFF)
    }

    private fun savePickedColor() {
        val color = pickedColor()
        updateColorUi(color)
        lifecycleScope.launch {
            repo.setMaterialCustomColor(color)
            repo.setMaterialColorMode("CUSTOM")
            renderPreview(WidgetStyle.MATERIAL_YOU)
            ScheduleWidgetProvider.refreshAll(this@SettingsActivity)
        }
    }

    /**
     * Live preview: inflate đúng layout widget + WidgetTheme thật với 3 tiết mẫu
     * (đã học / đang học / sắp tới) để user thấy trước chính xác widget sẽ trông thế nào.
     * Màu Material CUSTOM / Minimal đen giải quyết bằng hàm WidgetTheme.resolve dùng chung với widget.
     */
    private suspend fun renderPreview(style: WidgetStyle) {
        val theme = WidgetTheme.resolve(
            style,
            repo.materialColorModeFlow.first(),
            repo.materialCustomColorFlow.first(),
            repo.minimalThemeFlow.first(),
            repo.glassModeFlow.first(),
        )
        val root = findViewById<LinearLayout>(R.id.preview_root)
        if (theme.bgColor != null) {
            val gd = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = resources.displayMetrics.density * 16f
                setColor(theme.bgColor)
            }
            root.background = gd
        } else {
            root.setBackgroundResource(theme.backgroundRes)
        }
        root.removeAllViews()

        val title = TextView(this).apply {
            text = "Thứ Hai 08/12"
            textSize = 14f
            setTextColor(theme.titleColor)
            gravity = android.view.Gravity.CENTER
        }
        root.addView(title)

        listOf(
            Triple("07:00–07:45", "Toán", PeriodStatus.DONE),
            Triple("08:00–08:45", "Ngữ văn", PeriodStatus.ONGOING),
            Triple("09:00–09:45", "Tiếng Anh", PeriodStatus.UPCOMING),
        ).forEach { (time, subject, status) ->
            val row = layoutInflater.inflate(R.layout.widget_period_row, root, false) as LinearLayout
            row.findViewById<TextView>(R.id.row_time).apply {
                text = time
                setTextColor(theme.timeColor)
            }
            row.findViewById<TextView>(R.id.row_subject).apply {
                text = subject
                setTextColor(theme.subjectColor)
            }
            row.findViewById<TextView>(R.id.row_note).visibility = View.GONE
            row.findViewById<TextView>(R.id.row_state).apply {
                when (status) {
                    PeriodStatus.DONE -> {
                        setTextColor(withAlpha(theme.timeColor, theme.doneAlpha))
                        text = "✓"
                    }
                    PeriodStatus.ONGOING -> {
                        row.setBackgroundResource(R.drawable.widget_row_ongoing)
                        setTextColor(theme.subjectColor)
                        text = "▶"
                    }
                    else -> text = ""
                }
            }
            if (status == PeriodStatus.DONE) {
                row.findViewById<TextView>(R.id.row_time)
                    .setTextColor(withAlpha(theme.timeColor, theme.doneAlpha))
                row.findViewById<TextView>(R.id.row_subject)
                    .setTextColor(withAlpha(theme.subjectColor, theme.doneAlpha))
            }
            root.addView(row)
        }
        applyPreviewAlpha(root, repo.backgroundAlphaFlow.first())
    }

    private fun applyPreviewAlpha(root: LinearLayout, alpha: Int) {
        root.background?.mutate()?.alpha = (alpha.coerceIn(0, 100) * 255 / 100)
    }

    private fun withAlpha(argb: Int, alpha: Float): Int =
        (argb and 0x00FFFFFF) or ((alpha * 255).toInt() shl 24)
}
