package com.nex.pic

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.animation.DecelerateInterpolator
import android.view.animation.PathInterpolator
import android.widget.OverScroller
import androidx.appcompat.widget.AppCompatImageView
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * - Ketuk dua kali: zoom ke titik ketukan, ketuk dua kali lagi: kembali 100% (muat layar).
 * - Cubit dua jari: zoom in / zoom out.
 * - Geser saat ter-zoom; di tepi gambar, geseran diteruskan ke ViewPager (ganti gambar).
 *
 * Bila Prefs.smoothZoom aktif ("Zoom dan geser halus"):
 * - Fling: foto meluncur dengan momentum lalu melambat pelan (OverScroller).
 * - Pantulan lembut di tepi atas/bawah saat geser dan fling.
 * - Zoom ketuk dua kali / tombol dianimasikan lebih panjang dan mulus.
 * - Cubit boleh sedikit melewati batas lalu kembali dengan animasi saat dilepas;
 *   geser dua jari saat cubit ikut memindahkan foto.
 * Bila nonaktif, perilaku sama seperti sebelumnya.
 */
class ZoomImageView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) :
    AppCompatImageView(ctx, attrs) {

    var onSingleTap: (() -> Unit)? = null

    private val mx = Matrix()
    private val vals = FloatArray(9)
    private val rect = RectF()
    private var minScale = 1f
    private val maxScale get() = minScale * 8f
    private var anim: ValueAnimator? = null

    private val density = ctx.resources.displayMetrics.density
    private val scroller = OverScroller(ctx)
    private val smoothInterp = PathInterpolator(0.2f, 0f, 0f, 1f)
    private var flung = false
    private var lastFx = 0f
    private var lastFy = 0f

    // batas translasi (posisi kiri/atas gambar) hasil calcBounds()
    private var bMinX = 0f
    private var bMaxX = 0f
    private var bMinY = 0f
    private var bMaxY = 0f

    private val flingRunnable = object : Runnable {
        override fun run() {
            if (!scroller.computeScrollOffset()) return
            if (calcRect()) {
                mx.postTranslate(scroller.currX - rect.left, scroller.currY - rect.top)
                imageMatrix = mx
            }
            postOnAnimation(this)
        }
    }

    private val scaleDetector = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScaleBegin(d: ScaleGestureDetector): Boolean {
            anim?.cancel()
            stopFling()
            lastFx = d.focusX
            lastFy = d.focusY
            parent?.requestDisallowInterceptTouchEvent(true)
            return true
        }

        override fun onScale(d: ScaleGestureDetector): Boolean {
            val cur = curScale()
            if (Prefs.smoothZoom) {
                var f = d.scaleFactor
                // sedikit tertahan saat melewati batas, lalu kembali saat dilepas
                if (cur >= maxScale && f > 1f) f = 1f + (f - 1f) * 0.35f
                if (cur <= minScale && f < 1f) f = 1f - (1f - f) * 0.35f
                val target = (cur * f).coerceIn(minScale * 0.8f, maxScale * 1.25f)
                val k = target / cur
                mx.postScale(k, k, d.focusX, d.focusY)
                mx.postTranslate(d.focusX - lastFx, d.focusY - lastFy)
                lastFx = d.focusX
                lastFy = d.focusY
            } else {
                val target = (cur * d.scaleFactor).coerceIn(minScale, maxScale)
                val f = target / cur
                mx.postScale(f, f, d.focusX, d.focusY)
            }
            fixTrans()
            imageMatrix = mx
            return true
        }

        override fun onScaleEnd(d: ScaleGestureDetector) {
            if (!Prefs.smoothZoom) return
            val cur = curScale()
            val t = cur.coerceIn(minScale, maxScale)
            if (abs(t - cur) > 1e-4f) animateTo(t, d.focusX, d.focusY)
        }
    })

    private val gd = GestureDetector(ctx, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            if (Prefs.tapSwap) toggleZoom(e.x, e.y) else onSingleTap?.invoke()
            return true
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            if (Prefs.tapSwap) onSingleTap?.invoke() else toggleZoom(e.x, e.y)
            return true
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            if (scaleDetector.isInProgress || !isZoomed()) return false
            if (Prefs.smoothZoom) return smoothScroll(dx, dy)
            val before = transX()
            mx.postTranslate(-dx, -dy)
            fixTrans()
            imageMatrix = mx
            val atEdge = abs(dx) > abs(dy) && abs(transX() - before) < 0.5f
            parent?.requestDisallowInterceptTouchEvent(!atEdge)
            return true
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
            if (!Prefs.smoothZoom || scaleDetector.isInProgress || !isZoomed() || !calcBounds()) return false
            anim?.cancel()
            val overY = if (bMaxY > bMinY) (48f * density).roundToInt() else 0
            scroller.forceFinished(true)
            scroller.fling(
                rect.left.roundToInt(), rect.top.roundToInt(),
                velocityX.roundToInt(), velocityY.roundToInt(),
                bMinX.roundToInt(), bMaxX.roundToInt(),
                bMinY.roundToInt(), bMaxY.roundToInt(),
                0, overY
            )
            flung = true
            postOnAnimation(flingRunnable)
            return true
        }
    })

    init {
        scaleType = ScaleType.MATRIX
    }

    override fun setImageDrawable(drawable: Drawable?) {
        super.setImageDrawable(drawable)
        fit()
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        fit()
    }

    override fun onDetachedFromWindow() {
        stopFling()
        anim?.cancel()
        super.onDetachedFromWindow()
    }

    private fun toggleZoom(x: Float, y: Float) {
        val target = if (isZoomed()) minScale else (minScale * Prefs.doubleTapZoom).coerceAtMost(maxScale)
        animateTo(target, x, y)
    }

    /** Dipakai tombol perbesar / perkecil. */
    fun zoomBy(factor: Float) {
        if (drawable == null) return
        animateTo((curScale() * factor).coerceIn(minScale, maxScale), width / 2f, height / 2f)
    }

    fun reset() {
        anim?.cancel()
        stopFling()
        fit()
    }

    private fun fit() {
        val d = drawable ?: return
        if (width == 0 || height == 0) return
        val dw = d.intrinsicWidth.toFloat()
        val dh = d.intrinsicHeight.toFloat()
        if (dw <= 0 || dh <= 0) return
        stopFling()
        val s = min(width / dw, height / dh)
        minScale = s
        mx.reset()
        mx.postScale(s, s)
        mx.postTranslate((width - dw * s) / 2f, (height - dh * s) / 2f)
        imageMatrix = mx
    }

    private fun curScale(): Float {
        mx.getValues(vals)
        return vals[Matrix.MSCALE_X]
    }

    private fun transX(): Float {
        mx.getValues(vals)
        return vals[Matrix.MTRANS_X]
    }

    private fun isZoomed() = curScale() > minScale * 1.02f

    private fun animateTo(target: Float, fx: Float, fy: Float) {
        anim?.cancel()
        stopFling()
        val smooth = Prefs.smoothZoom
        anim = ValueAnimator.ofFloat(curScale(), target).apply {
            duration = if (smooth) 360L else 220L
            interpolator = if (smooth) smoothInterp else DecelerateInterpolator()
            addUpdateListener {
                val f = (it.animatedValue as Float) / curScale()
                mx.postScale(f, f, fx, fy)
                fixTrans()
                imageMatrix = mx
            }
            start()
        }
    }

    // ---- geser & fling halus ----

    private fun calcRect(): Boolean {
        val d = drawable ?: return false
        rect.set(0f, 0f, d.intrinsicWidth.toFloat(), d.intrinsicHeight.toFloat())
        mx.mapRect(rect)
        return true
    }

    /** Hitung rect gambar dan batas posisi kiri/atas yang sah. */
    private fun calcBounds(): Boolean {
        if (!calcRect()) return false
        val w = rect.width()
        val h = rect.height()
        if (w <= width) {
            bMinX = (width - w) / 2f
            bMaxX = bMinX
        } else {
            bMinX = width - w
            bMaxX = 0f
        }
        if (h <= height) {
            bMinY = (height - h) / 2f
            bMaxY = bMinY
        } else {
            bMinY = height - h
            bMaxY = 0f
        }
        return true
    }

    private fun stopFling() {
        scroller.forceFinished(true)
        removeCallbacks(flingRunnable)
    }

    private fun smoothScroll(dx: Float, dy: Float): Boolean {
        stopFling()
        if (!calcBounds()) return false
        val beforeLeft = rect.left
        val newLeft = (rect.left - dx).coerceIn(bMinX, bMaxX)
        var newTop = bMinY
        if (bMaxY > bMinY) {
            val limit = 96f * density
            var ty = -dy
            val out = when {
                rect.top > bMaxY -> rect.top - bMaxY
                rect.top < bMinY -> bMinY - rect.top
                else -> 0f
            }
            val outward = (rect.top > bMaxY && ty > 0f) || (rect.top < bMinY && ty < 0f)
            // makin jauh keluar batas, makin berat ditarik (rubber band)
            if (out > 0f && outward) ty *= (0.5f * (1f - min(out / limit, 1f))).coerceAtLeast(0.03f)
            newTop = (rect.top + ty).coerceIn(bMinY - limit, bMaxY + limit)
        }
        mx.postTranslate(newLeft - rect.left, newTop - rect.top)
        imageMatrix = mx
        val atEdge = abs(dx) > abs(dy) && abs(newLeft - beforeLeft) < 0.5f
        parent?.requestDisallowInterceptTouchEvent(!atEdge)
        return true
    }

    /** Dipanggil saat jari dilepas tanpa fling: kembalikan foto yang tertarik keluar batas. */
    private fun springBackIfNeeded() {
        if (anim?.isRunning == true || !calcBounds()) return
        val top = rect.top
        if (top >= bMinY && top <= bMaxY) return
        scroller.forceFinished(true)
        val started = scroller.springBack(
            rect.left.roundToInt(), top.roundToInt(),
            bMinX.roundToInt(), bMaxX.roundToInt(),
            bMinY.roundToInt(), bMaxY.roundToInt()
        )
        if (started) postOnAnimation(flingRunnable)
    }

    private fun fixTrans() {
        val d = drawable ?: return
        rect.set(0f, 0f, d.intrinsicWidth.toFloat(), d.intrinsicHeight.toFloat())
        mx.mapRect(rect)
        var dx = 0f
        var dy = 0f
        if (rect.width() <= width) dx = (width - rect.width()) / 2f - rect.left
        else if (rect.left > 0) dx = -rect.left
        else if (rect.right < width) dx = width - rect.right
        if (rect.height() <= height) dy = (height - rect.height()) / 2f - rect.top
        else if (rect.top > 0) dy = -rect.top
        else if (rect.bottom < height) dy = height - rect.bottom
        mx.postTranslate(dx, dy)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (drawable == null) return false
        val smooth = Prefs.smoothZoom
        val action = e.actionMasked
        if (action == MotionEvent.ACTION_DOWN) {
            flung = false
            if (smooth) stopFling()
            if (isZoomed()) parent?.requestDisallowInterceptTouchEvent(true)
        }
        scaleDetector.onTouchEvent(e)
        gd.onTouchEvent(e)
        if (smooth && !flung && !scaleDetector.isInProgress &&
            (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)
        ) springBackIfNeeded()
        return true
    }
}
