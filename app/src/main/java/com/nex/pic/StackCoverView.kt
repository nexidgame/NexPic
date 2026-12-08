package com.nex.pic

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.ColorDrawable
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import com.bumptech.glide.Glide
import com.bumptech.glide.signature.ObjectKey
import com.google.android.material.color.MaterialColors

/** Sampul album bergaya tumpukan: foto depan, dua foto di belakangnya mengintip dari kanan. */
class StackCoverView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : ViewGroup(ctx, attrs) {

    private val front = cell(0)
    private val mid = cell(0x33000000)
    private val back = cell(0x66000000)
    private val d = resources.displayMetrics.density
    private var side = 0
    private var pile = 0
    private var off = 0

    private val themeBg = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurfaceContainer)

    private fun cell(shade: Int): ImageView {
        val iv = ImageView(context)
        iv.scaleType = ImageView.ScaleType.CENTER_CROP
        iv.background = ColorDrawable(0xFF1C1C1E.toInt())
        if (shade != 0) iv.setColorFilter(shade)
        return iv
    }

    init {
        addView(back)
        addView(mid)
        addView(front)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        pile = (w * 0.78f).toInt()
        side = (pile * 0.83f).toInt()
        off = (w - pile) / 2
        fun exact(v: Int) = MeasureSpec.makeMeasureSpec(v.coerceAtLeast(0), MeasureSpec.EXACTLY)
        front.measure(exact(side), exact(side))
        val inset1 = (4 * d).toInt()
        val inset2 = (8 * d).toInt()
        val midW = (pile * 0.92f).toInt() - (pile * 0.09f).toInt()
        mid.measure(exact(midW), exact(side - 2 * inset1))
        back.measure(exact(pile - (pile * 0.17f).toInt()), exact(side - 2 * inset2))
        setMeasuredDimension(w, side)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val inset1 = (4 * d).toInt()
        val inset2 = (8 * d).toInt()
        front.layout(off, 0, off + side, side)
        mid.layout(off + (pile * 0.09f).toInt(), inset1, off + (pile * 0.92f).toInt(), side - inset1)
        back.layout(off + (pile * 0.17f).toInt(), inset2, off + pile, side - inset2)
    }

    private fun load(iv: ImageView, m: MediaItem?, folder: Boolean = false) {
        if (m == null) {
            Glide.with(iv).clear(iv)
            if (folder) {
                // folder tanpa media: kartu gelap dengan ikon folder abu-abu
                val pad = (22 * d).toInt()
                iv.background = ColorDrawable(0xFF1C1C1E.toInt())
                iv.scaleType = ImageView.ScaleType.FIT_CENTER
                iv.setPadding(pad, pad, pad, pad)
                iv.imageTintList = ColorStateList.valueOf(0xFF8A8A8E.toInt())
                iv.setImageResource(R.drawable.ic_folder)
            } else {
                iv.background = ColorDrawable(themeBg)
                iv.setPadding(0, 0, 0, 0)
                iv.imageTintList = null
                iv.setImageDrawable(null)
            }
            return
        }
        iv.imageTintList = null
        iv.background = ColorDrawable(themeBg)
        iv.setPadding(0, 0, 0, 0)
        iv.scaleType = ImageView.ScaleType.CENTER_CROP
        Glide.with(iv).load(m.uri).signature(ObjectKey("${m.modified}_${m.size}")).override(360).centerCrop().into(iv)
    }

    /** Lapisan kosong gelap (kartu di belakang folder tanpa media). */
    private fun blank(iv: ImageView, color: Int) {
        Glide.with(iv).clear(iv)
        iv.imageTintList = null
        iv.setPadding(0, 0, 0, 0)
        iv.setImageDrawable(null)
        iv.background = ColorDrawable(color)
    }

    fun bind(items: List<MediaItem>, folder: Boolean) {
        load(front, items.getOrNull(0), folder)
        if (folder && items.isEmpty()) {
            // folder tanpa media tetap tampil bertumpuk: dua kartu gelap mengintip di belakang
            mid.visibility = View.VISIBLE
            back.visibility = View.VISIBLE
            blank(mid, 0xFF141416.toInt())
            blank(back, 0xFF0B0B0C.toInt())
            return
        }
        mid.visibility = if (items.size > 1) View.VISIBLE else View.GONE
        back.visibility = if (items.size > 2) View.VISIBLE else View.GONE
        if (items.size > 1) load(mid, items[1])
        if (items.size > 2) load(back, items[2])
    }

    fun clear() {
        listOf(front, mid, back).forEach { Glide.with(it).clear(it) }
    }
}
