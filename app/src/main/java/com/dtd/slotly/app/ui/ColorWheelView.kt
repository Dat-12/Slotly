package com.dtd.slotly.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Bánh xe màu HSV: góc = hue, bán kính = saturation. Độ sáng do SeekBar bên ngoài quyết định
 * nên bánh xe luôn vẽ ở V=1 cho dễ nhìn; màu cuối cùng do Activity ghép với thanh sáng.
 */
class ColorWheelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val hsv = floatArrayOf(280f, 0.6f, 1f)
    private var wheel: Bitmap? = null
    private var radius = 0f
    private var centerX = 0f
    private var centerY = 0f
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    /** Đang kéo: cập nhật preview. */
    var onChanging: ((Int) -> Unit)? = null

    /** Thả tay: lưu màu. */
    var onPicked: ((Int) -> Unit)? = null

    /** Khôi phục màu đã lưu (bỏ qua độ sáng, Activity tự set SeekBar). */
    fun setHueSat(color: Int) {
        val tmp = FloatArray(3)
        Color.colorToHSV(color, tmp)
        hsv[0] = tmp[0]
        hsv[1] = tmp[1]
        invalidate()
    }

    /** Màu hue/sat đang chọn ở độ sáng tối đa; Activity thay V bằng thanh sáng. */
    fun hueSatColor(): Int = Color.HSVToColor(floatArrayOf(hsv[0], hsv[1], 1f))

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        radius = min(w, h) / 2f - 4f * resources.displayMetrics.density
        if (radius <= 0f) return
        centerX = w / 2f
        centerY = h / 2f
        wheel = buildWheel((radius * 2f).toInt().coerceAtLeast(1))
    }

    private fun buildWheel(size: Int): Bitmap {
        val pixels = IntArray(size * size)
        val r = size / 2f
        val tmp = floatArrayOf(0f, 0f, 1f)
        for (y in 0 until size) {
            val dy = y - r + 0.5f
            for (x in 0 until size) {
                val dx = x - r + 0.5f
                val d = sqrt(dx * dx + dy * dy)
                if (d > r) continue
                var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                if (deg < 0f) deg += 360f
                tmp[0] = deg
                tmp[1] = d / r
                pixels[y * size + x] = Color.HSVToColor(tmp)
            }
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    override fun onDraw(canvas: Canvas) {
        val bmp = wheel ?: return
        canvas.drawBitmap(bmp, centerX - radius, centerY - radius, null)

        val angle = Math.toRadians(hsv[0].toDouble())
        val dist = hsv[1] * radius
        val px = centerX + (cos(angle) * dist).toFloat()
        val py = centerY + (sin(angle) * dist).toFloat()
        val dp = resources.displayMetrics.density
        stroke.color = 0x66000000
        stroke.strokeWidth = 2f * dp
        canvas.drawCircle(px, py, 10f * dp, stroke)
        stroke.color = Color.WHITE
        stroke.strokeWidth = 2.5f * dp
        canvas.drawCircle(px, py, 8f * dp, stroke)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val dx = event.x - centerX
        val dy = event.y - centerY
        val dist = sqrt(dx * dx + dy * dy)
        if (radius <= 0f || dist > radius + 12f * resources.displayMetrics.density) return false

        var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
        if (deg < 0f) deg += 360f
        hsv[0] = deg
        hsv[1] = (dist / radius).coerceIn(0f, 1f)
        invalidate()

        val color = hueSatColor()
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> onChanging?.invoke(color)
            MotionEvent.ACTION_UP -> onPicked?.invoke(color)
        }
        return true
    }
}
