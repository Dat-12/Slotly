package com.dtd.slotly.app.widget

import android.graphics.Color
import com.dtd.slotly.R

/**
 * 3 phong cách widget. Đổi màu chỉ cần sửa trong các nhánh `of()`.
 * shortcut: Material You AUTO mới dùng palette tĩnh, chưa ăn màu wallpaper thật (dynamicColor cần API 31+), hoàn thiện khi build APK trên máy thật.
 */
enum class WidgetStyle { GLASS, MATERIAL_YOU, MINIMAL }

data class WidgetTheme(
    val style: WidgetStyle,
    val backgroundRes: Int,
    val titleColor: Int,
    val timeColor: Int,
    val subjectColor: Int,
    val noteColor: Int,
    val doneAlpha: Float,
    val bgColor: Int? = null, // khác null: vẽ nền bằng setBackgroundColor thay vì backgroundRes
) {
    companion object {
        fun of(style: WidgetStyle): WidgetTheme {
            val dark = Color.WHITE
            val ink = 0xFF1B1B1F.toInt()
            val muted = 0xFF79747E.toInt()
            return when (style) {
                WidgetStyle.GLASS -> WidgetTheme(
                    style, R.drawable.widget_bg_glass,
                    titleColor = dark, timeColor = 0xCCFFFFFF.toInt(),
                    subjectColor = dark, noteColor = 0xB3FFFFFF.toInt(),
                    doneAlpha = 0.4f,
                )
                WidgetStyle.MATERIAL_YOU -> WidgetTheme(
                    style, R.drawable.widget_bg_material,
                    titleColor = ink, timeColor = muted,
                    subjectColor = ink, noteColor = 0xFF49454F.toInt(),
                    doneAlpha = 0.4f,
                )
                WidgetStyle.MINIMAL -> WidgetTheme(
                    style, R.drawable.widget_bg_minimal,
                    titleColor = ink, timeColor = muted,
                    subjectColor = ink, noteColor = 0xFF49454F.toInt(),
                    doneAlpha = 0.4f,
                )
            }
        }

        /**
         * Theme cuối cùng sau khi áp cài đặt DataStore — dùng chung bởi widget thật và
         * renderPreview (SettingsActivity) để 2 nơi không bao giờ lệch màu:
         * Material CUSTOM: nền theo màu user, chữ tự đảo sáng/tối theo độ sáng nền.
         * Minimal BLACK: nền đen, chữ trắng.
         */
        fun resolve(
            style: WidgetStyle,
            materialColorMode: String,
            materialCustomColor: Int,
            minimalTheme: String,
            glassMode: String,
        ): WidgetTheme {
            val base = of(style)
            val ink = 0xFF1B1B1F.toInt()
            val muted = 0xFF79747E.toInt()
            return when (style) {
                WidgetStyle.GLASS -> when (glassMode) {
                    // Frosted: gần trong suốt + trắng rất nhẹ. Soft: liquid glass (sheen + viền sáng).
                    "FROSTED" -> base.copy(backgroundRes = R.drawable.widget_bg_glass_frosted)
                    "SOFT" -> base.copy(backgroundRes = R.drawable.widget_bg_glass_soft)
                    else -> base
                }
                WidgetStyle.MATERIAL_YOU -> if (materialColorMode == "CUSTOM") {
                    // Luminance theo công thức ITU-R 601, ngưỡng 128.
                    val bg = materialCustomColor
                    val light =
                        ((bg shr 16 and 0xFF) * 299 + (bg shr 8 and 0xFF) * 587 + (bg and 0xFF) * 114) / 1000 > 128
                    base.copy(
                        bgColor = bg,
                        titleColor = if (light) ink else Color.WHITE,
                        timeColor = if (light) muted else 0xB3FFFFFF.toInt(),
                        subjectColor = if (light) ink else Color.WHITE,
                        noteColor = if (light) 0xFF49454F.toInt() else 0x99FFFFFF.toInt(),
                    )
                } else base
                WidgetStyle.MINIMAL -> if (minimalTheme == "BLACK") {
                    base.copy(
                        backgroundRes = R.drawable.widget_bg_minimal_black,
                        titleColor = Color.WHITE,
                        timeColor = 0xB3FFFFFF.toInt(),
                        subjectColor = Color.WHITE,
                        noteColor = 0x99FFFFFF.toInt(),
                    )
                } else base
                else -> base
            }
        }
    }
}
