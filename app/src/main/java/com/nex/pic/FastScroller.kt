package com.nex.pic

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import kotlin.math.ceil

/**
 * Fast scroller di atas [list]: handle yang bisa ditarik + gelembung teks sesuai urutan.
 * Vertikal (handle di kanan) dan horizontal (handle di bawah). Handle hanya aktif bila isi
 * minimal 3x ukuran layar; bila kurang, hanya garis tipis saat digulir.
 */
@SuppressLint("ViewConstructor")
class FastScroller private constructor(
    context: Context,
    private val list: RecyclerView,
    private val label: (Int) -> String?
) : View(context) {

    companion object {
        fun attach(list: RecyclerView, label: (Int) -> String?) {
            val parent = list.parent as ViewGroup
            val v = FastScroller(list.context, list, label)
            // tepat di atas daftar, tetap di bawah bilah atas
            parent.addView(v, parent.indexOfChild(list) + 1, ViewGroup.LayoutParams(-1, -1))
        }
    }

    private class Info(
        val lm: LinearLayoutManager, val vertical: Boolean, val spans: Int,
        val size: Int, val viewport: Int, val max: Int, val fast: Boolean
    )

    private val dp = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val arrow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 16 * resources.displayMetrics.scaledDensity }
    private val handle = RectF()
    private val path = Path()
    private var active = false
    private var dragging = false
    private var fraction = 0f
    private var grab = 0f
    private var bubble: String? = null
    private val hide = Runnable {
        active = false
        systemGestureExclusionRects = emptyList()
        invalidate()
    }

    init {
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                if (dragging) return
                if (dx != 0 || dy != 0) wake()
                else if (active) invalidate()
            }
        })
    }

    private fun wake() {
        active = true
        removeCallbacks(hide)
        postDelayed(hide, 1000L)
        invalidate()
    }

    private fun info(): Info? {
        val lm = list.layoutManager as? LinearLayoutManager ?: return null
        val count = list.adapter?.itemCount ?: 0
        val child = list.getChildAt(0) ?: return null
        if (count == 0) return null
        val vertical = lm.orientation == RecyclerView.VERTICAL
        val spans = (lm as? GridLayoutManager)?.spanCount ?: 1
        val size = if (vertical) lm.getDecoratedMeasuredHeight(child) else lm.getDecoratedMeasuredWidth(child)
        val viewport = if (vertical) list.height - list.paddingTop - list.paddingBottom
        else list.width - list.paddingLeft - list.paddingRight
        if (size <= 0 || viewport <= 0) return null
        val total = ceil(count / spans.toDouble()).toInt() * size
        val max = total - viewport
        if (max <= 0) return null
        return Info(lm, vertical, spans, size, viewport, max, total >= viewport * 3)
    }

    private fun currentFraction(i: Info): Float {
        val first = i.lm.findFirstVisibleItemPosition()
        val v = i.lm.findViewByPosition(first) ?: return fraction
        val start = if (i.vertical) i.lm.getDecoratedTop(v) - list.paddingTop
        else i.lm.getDecoratedLeft(v) - list.paddingLeft
        return (((first / i.spans) * i.size - start) / i.max.toFloat()).coerceIn(0f, 1f)
    }

    /** Panjang handle & jarak tempuhnya. */
    private fun length(i: Info) = if (i.fast) 56 * dp else (i.viewport * i.viewport / (i.viewport + i.max).toFloat()).coerceAtLeast(24 * dp)

    private fun place(i: Info) {
        val len = length(i)
        val thick = if (i.fast) 28 * dp else 3 * dp
        val pos = (i.viewport - len) * fraction
        if (i.vertical) {
            val right = width - list.paddingRight - 2 * dp
            val top = list.paddingTop + pos
            handle.set(right - thick, top, right, top + len)
        } else {
            val bottom = height - list.paddingBottom - 2 * dp
            val left = list.paddingLeft + pos
            handle.set(left, bottom - thick, left + len, bottom)
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (!active && !dragging) return
        val i = info() ?: return
        if (!dragging) fraction = currentFraction(i)
        place(i)
        val primary = MaterialColors.getColor(this, android.R.attr.colorPrimary)
        val onPrimary = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnPrimary)
        fill.color = primary
        val r = if (i.fast) 8 * dp else 2 * dp
        canvas.drawRoundRect(handle, r, r, fill)
        if (!i.fast) return

        // dua panah penunjuk arah geser
        arrow.color = onPrimary
        val cx = handle.centerX()
        val cy = handle.centerY()
        canvas.save()
        if (!i.vertical) canvas.rotate(-90f, cx, cy)
        for (dir in intArrayOf(-1, 1)) {
            path.reset()
            path.moveTo(cx - 6 * dp, cy + dir * 4 * dp)
            path.lineTo(cx + 6 * dp, cy + dir * 4 * dp)
            path.lineTo(cx, cy + dir * 11 * dp)
            path.close()
            canvas.drawPath(path, arrow)
        }
        canvas.restore()
        systemGestureExclusionRects = listOf(Rect().also { handle.roundOut(it) })

        val s = bubble?.takeIf { dragging && it.isNotEmpty() } ?: return
        val pad = 12 * dp
        val maxW = 220 * dp
        val shown = TextUtils.ellipsize(s, text, maxW - pad * 2, TextUtils.TruncateAt.END).toString()
        val w = text.measureText(shown) + pad * 2
        val h = 40 * dp
        val left: Float
        val top: Float
        if (i.vertical) {
            left = handle.left - w - 24 * dp
            top = (cy - h / 2).coerceAtLeast(list.paddingTop.toFloat())
        } else {
            left = (cx - w / 2).coerceIn(0f, (width - w).coerceAtLeast(0f))
            top = handle.top - h - 24 * dp
        }
        fill.color = primary
        canvas.drawRoundRect(left, top, left + w, top + h, 8 * dp, 8 * dp, fill)
        text.color = onPrimary
        canvas.drawText(shown, left + pad, top + h / 2 - (text.ascent() + text.descent()) / 2, text)
    }

    private fun dragTo(i: Info, e: MotionEvent) {
        val track = i.viewport - length(i)
        if (track <= 0) return
        val p = if (i.vertical) e.y - list.paddingTop else e.x - list.paddingLeft
        fraction = ((p - grab) / track).coerceIn(0f, 1f)
        val target = (fraction * i.max).toInt()
        val pos = (target / i.size) * i.spans
        i.lm.scrollToPositionWithOffset(pos, -(target % i.size))
        bubble = label(pos)
        invalidate()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val i = info()
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!active || i == null || !i.fast) return false
                place(i)
                val extra = 12 * dp
                if (event.x < handle.left - extra || event.x > handle.right + extra ||
                    event.y < handle.top - extra || event.y > handle.bottom + extra
                ) return false // sentuhan lain diteruskan ke daftar
                dragging = true
                grab = if (i.vertical) event.y - handle.top else event.x - handle.left
                removeCallbacks(hide)
                list.stopScroll()
                parent.requestDisallowInterceptTouchEvent(true)
                dragTo(i, event)
            }
            MotionEvent.ACTION_MOVE -> if (dragging && i != null) dragTo(i, event)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                bubble = null
                wake()
            }
        }
        return true
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(hide)
        super.onDetachedFromWindow()
    }
}
