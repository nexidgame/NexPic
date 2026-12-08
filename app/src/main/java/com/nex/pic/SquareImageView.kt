package com.nex.pic

import android.content.Context
import android.util.AttributeSet
import android.view.View.MeasureSpec
import androidx.appcompat.widget.AppCompatImageView

/** Kotak persegi; bila [ratio] (tinggi/lebar) diubah, tinggi mengikuti rasio itu (mode Ditumpuk). */
class SquareImageView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) :
    AppCompatImageView(ctx, attrs) {

    var ratio = 1f
        set(v) {
            if (field != v) {
                field = v
                requestLayout()
            }
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (ratio == 1f) {
            super.onMeasure(widthMeasureSpec, widthMeasureSpec)
        } else {
            val w = MeasureSpec.getSize(widthMeasureSpec)
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec((w * ratio).toInt(), MeasureSpec.EXACTLY))
        }
    }
}
