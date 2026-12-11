package com.nex.pic

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import androidx.core.graphics.ColorUtils
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder

/**
 * Pilihan warna tema berbentuk kotak-kotak warna (swatches) persegi bersudut halus; yang aktif diberi centang dan garis tepi.
 * Nilai yang disimpan = kunci palet (palette_values), dibaca oleh BaseActivity untuk memilih tema.
 */
class PalettePreference(context: Context, attrs: AttributeSet?) : Preference(context, attrs) {

    init {
        layoutResource = R.layout.pref_palette
        isSelectable = false
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        val grid = holder.findViewById(R.id.palette_grid) as? GridLayout ?: return
        grid.removeAllViews()
        grid.alpha = if (isEnabled) 1f else 0.4f
        val res = context.resources
        val keys = res.getStringArray(R.array.palette_values)
        val names = res.getStringArray(R.array.palette_entries)
        val colors = res.getStringArray(R.array.palette_colors)
        val current = getPersistedString("blue")
        val d = res.displayMetrics.density
        val size = (40 * d).toInt()
        val gap = (4 * d).toInt()
        val stroke = (2 * d).toInt()
        val onSurface = com.google.android.material.color.MaterialColors.getColor(
            grid, com.google.android.material.R.attr.colorOnSurface
        )
        keys.forEachIndexed { i, key ->
            val color = Color.parseColor(colors[i])
            val selected = key == current
            val cell = FrameLayout(context)
            cell.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 6 * d
                setColor(color)
                setStroke(if (selected) stroke else 1, if (selected) onSurface else 0x33000000)
            }
            cell.contentDescription = names[i]
            if (selected) {
                val check = ImageView(context)
                check.setImageResource(R.drawable.ic_check)
                check.setColorFilter(if (ColorUtils.calculateLuminance(color) > 0.55) 0xFF1A1A1A.toInt() else Color.WHITE)
                cell.addView(check, FrameLayout.LayoutParams(size * 6 / 10, size * 6 / 10, Gravity.CENTER))
            }
            cell.setOnClickListener {
                if (isEnabled && !selected && callChangeListener(key)) {
                    persistString(key)
                    notifyChanged()
                }
            }
            val lp = GridLayout.LayoutParams().apply {
                width = size
                height = size
                setMargins(gap, gap, gap, gap)
            }
            grid.addView(cell, lp)
        }
    }
}
