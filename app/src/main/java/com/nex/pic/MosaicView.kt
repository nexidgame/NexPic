package com.nex.pic

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import com.bumptech.glide.Glide
import com.bumptech.glide.signature.ObjectKey
import com.google.android.material.color.MaterialColors

/** Kolase persegi sampul album: sampai 4 foto (2x2), rapat tanpa jarak lebar. */
class MosaicView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : ViewGroup(ctx, attrs) {

    private val cells = List(4) {
        ImageView(context).also { iv ->
            iv.scaleType = ImageView.ScaleType.CENTER_CROP
            iv.background = ColorDrawable(MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurfaceContainer))
            addView(iv)
        }
    }
    private val themeBg = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurfaceContainer)
    private var count = 0
    private val d = resources.displayMetrics.density

    private fun rects(w: Int): List<Rect> {
        val g = d.toInt().coerceAtLeast(1)
        val half = (w - g) / 2
        return when {
            count <= 1 -> listOf(Rect(0, 0, w, w))
            count == 2 -> listOf(Rect(0, 0, half, w), Rect(half + g, 0, w, w))
            count == 3 -> listOf(Rect(0, 0, half, half), Rect(half + g, 0, w, half), Rect(0, half + g, w, w))
            else -> listOf(Rect(0, 0, half, half), Rect(half + g, 0, w, half), Rect(0, half + g, half, w), Rect(half + g, half + g, w, w))
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        rects(w).forEachIndexed { i, r ->
            cells[i].measure(
                MeasureSpec.makeMeasureSpec(r.width(), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(r.height(), MeasureSpec.EXACTLY)
            )
        }
        setMeasuredDimension(w, w)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        rects(r - l).forEachIndexed { i, rc -> cells[i].layout(rc.left, rc.top, rc.right, rc.bottom) }
    }

    fun bind(items: List<MediaItem>, folder: Boolean) {
        val n = items.size.coerceAtMost(4)
        val changedCount = n != count
        count = n
        for (i in 0 until 4) {
            val iv = cells[i]
            val m = items.getOrNull(i)
            val show = i < maxOf(n, 1)
            iv.visibility = if (show) View.VISIBLE else View.GONE
            if (!show) {
                Glide.with(iv).clear(iv)
                continue
            }
            if (m == null) {
                Glide.with(iv).clear(iv)
                if (folder) {
                    // folder tanpa media: kotak gelap dengan ikon folder abu-abu besar
                    val pad = (36 * d).toInt()
                    iv.background = ColorDrawable(0xFF1C1C1E.toInt())
                    iv.scaleType = ImageView.ScaleType.FIT_CENTER
                    iv.setPadding(pad, pad, pad, pad)
                    iv.imageTintList = ColorStateList.valueOf(0xFF8A8A8E.toInt())
                    iv.setImageResource(R.drawable.ic_folder)
                } else {
                    iv.background = ColorDrawable(themeBg)
                    iv.imageTintList = null
                    iv.setImageDrawable(null)
                }
            } else {
                iv.imageTintList = null
                iv.background = ColorDrawable(themeBg)
                iv.setPadding(0, 0, 0, 0)
                iv.scaleType = ImageView.ScaleType.CENTER_CROP
                Glide.with(iv).load(m.uri).signature(ObjectKey("${m.modified}_${m.size}")).override(280).centerCrop().into(iv)
            }
        }
        if (changedCount) requestLayout()
    }

    fun clear() {
        cells.forEach { Glide.with(it).clear(it) }
    }
}
