package com.nex.pic

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.TypedValue
import android.view.View
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt

/**
 * Panel indikator vertikal (dipakai gestur volume dan kecerahan di pemutar video):
 * angka level di atas, garis level biru di tengah, ikon di bawah.
 */
class LevelIndicator(ctx: Context, iconRes: Int) : View(ctx) {

    private val d = ctx.resources.displayMetrics.density
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC2E2E2E.toInt() }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x66FFFFFF
        strokeWidth = 3 * d
        strokeCap = Paint.Cap.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF3B82F6.toInt()
        strokeWidth = 3 * d
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 14f, ctx.resources.displayMetrics)
    }
    private val icon = ContextCompat.getDrawable(ctx, iconRes)?.mutate()
    private val box = RectF()

    /** Isi garis biru, 0-100. */
    var percent: Int = 0
        set(v) {
            field = v.coerceIn(0, 100)
            invalidate()
        }

    /** Angka kecil di bagian atas panel (tingkat level, mis. 0-15). */
    var label: String = "0"
        set(v) {
            field = v
            invalidate()
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension((44 * d).roundToInt(), (190 * d).roundToInt())
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        box.set(0f, 0f, w, h)
        canvas.drawRoundRect(box, w / 2f, w / 2f, bg)
        val cx = w / 2f
        canvas.drawText(label, cx, 28 * d, textPaint)
        val top = 42 * d
        val bottom = h - 52 * d
        canvas.drawLine(cx, top, cx, bottom, trackPaint)
        if (percent > 0) {
            val y = bottom - (bottom - top) * percent / 100f
            canvas.drawLine(cx, y, cx, bottom, fillPaint)
        }
        icon?.let {
            val s = (22 * d).roundToInt()
            val l = (cx - s / 2f).roundToInt()
            val t = (h - 16 * d - s).roundToInt()
            it.setBounds(l, t, l + s, t + s)
            it.draw(canvas)
        }
    }
}
