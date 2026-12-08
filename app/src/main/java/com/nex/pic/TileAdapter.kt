package com.nex.pic

import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.signature.ObjectKey
import com.nex.pic.databinding.ItemGridBinding
import com.nex.pic.databinding.ItemRowBinding
import com.nex.pic.databinding.ItemStackBinding
import com.nex.pic.databinding.ItemTileBinding

/** [item] null = folder tanpa media (Penjelajah): ditampilkan sebagai ikon folder. */
data class Tile(
    val key: Long,
    val title: String?,
    val sub: String?,
    val item: MediaItem?,
    val line2: String? = null,
    val line3: String? = null,
    /** Sampai 4 media untuk tampilan Ditumpuk / Grid (kolase); kosong = hanya [item]. */
    val covers: List<MediaItem> = emptyList()
)

class TileAdapter(
    private val onClick: (Int, Tile) -> Unit,
    private val onLong: ((Int, Tile) -> Unit)? = null
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    class VH(val b: ItemTileBinding) : RecyclerView.ViewHolder(b.root)
    class RowVH(val b: ItemRowBinding) : RecyclerView.ViewHolder(b.root)
    class StackVH(val b: ItemStackBinding) : RecyclerView.ViewHolder(b.root)
    class GridVH(val b: ItemGridBinding) : RecyclerView.ViewHolder(b.root)

    var tiles: List<Tile> = emptyList()
        set(v) {
            field = v
            notifyDataSetChanged()
        }

    /** Ukuran sisi kotak (px) untuk grid horizontal; 0 = ukuran bawaan (grid vertikal). */
    var cell: Int = 0
        set(v) {
            if (field == v) return
            field = v
            notifyDataSetChanged()
        }

    /** 0 = default, 1 = ditumpuk, 2 = grid, 3 = daftar. */
    var style: Int = 0
        set(v) {
            if (field == v) return
            field = v
            notifyDataSetChanged()
        }

    var selected: Set<Long> = emptySet()
        set(v) {
            field = v
            notifyDataSetChanged()
        }

    // tipe tampilan mengikuti [style]: 0 tile, 1 tumpukan, 2 kolase, 3 baris
    override fun getItemViewType(position: Int) = style

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inf = LayoutInflater.from(parent.context)
        return when (viewType) {
            1 -> StackVH(ItemStackBinding.inflate(inf, parent, false))
            2 -> GridVH(ItemGridBinding.inflate(inf, parent, false))
            3 -> RowVH(ItemRowBinding.inflate(inf, parent, false))
            else -> VH(ItemTileBinding.inflate(inf, parent, false))
        }
    }

    private fun label(tv: android.widget.TextView, t: Tile) {
        val ss = SpannableStringBuilder(t.title ?: "")
        if (t.sub != null) {
            val st = ss.length
            ss.append("  ").append(t.sub)
            ss.setSpan(RelativeSizeSpan(0.85f), st, ss.length, 0)
            ss.setSpan(ForegroundColorSpan((tv.currentTextColor and 0x00FFFFFF) or 0xAA000000.toInt()), st, ss.length, 0)
        }
        tv.text = ss
    }

    private fun covers(t: Tile): List<MediaItem> = t.covers.ifEmpty { listOfNotNull(t.item) }

    override fun getItemCount() = tiles.size

    private fun load(img: ImageView, t: Tile, crop: Boolean) {
        val m = t.item
        if (m == null) {
            Glide.with(img).clear(img)
            val pad = (28 * img.resources.displayMetrics.density).toInt()
            img.scaleType = ImageView.ScaleType.FIT_CENTER
            img.setPadding(pad, pad, pad, pad)
            img.setImageResource(R.drawable.ic_folder)
            return
        }
        img.setPadding(0, 0, 0, 0)
        img.scaleType = ImageView.ScaleType.FIT_CENTER
        val req = Glide.with(img).load(m.uri).signature(ObjectKey("${m.modified}_${m.size}")).override(320)
        if (crop) req.centerCrop().into(img) else req.fitCenter().into(img)
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val t = tiles[position]
        val sel = t.key in selected
        if (holder is StackVH) {
            val b = holder.b
            b.stack.bind(covers(t), t.item == null)
            label(b.title, t)
            b.root.setBackgroundColor(if (sel) 0x552F6FED else 0)
            b.root.setOnClickListener { onClick(holder.bindingAdapterPosition, t) }
            b.root.setOnLongClickListener {
                onLong?.invoke(holder.bindingAdapterPosition, t)
                onLong != null
            }
            return
        }
        if (holder is GridVH) {
            val b = holder.b
            b.mosaic.bind(covers(t), t.item == null)
            label(b.title, t)
            val bar = com.google.android.material.color.MaterialColors.getColor(b.title, com.google.android.material.R.attr.colorSurfaceContainerHigh)
            b.title.setBackgroundColor(androidx.core.graphics.ColorUtils.setAlphaComponent(bar, 170))
            b.root.setBackgroundColor(if (sel) 0x552F6FED else 0)
            b.root.setOnClickListener { onClick(holder.bindingAdapterPosition, t) }
            b.root.setOnLongClickListener {
                onLong?.invoke(holder.bindingAdapterPosition, t)
                onLong != null
            }
            return
        }
        if (holder is RowVH) {
            val b = holder.b
            // baris hanya berisi nama (momen): thumbnail dan tinggi baris dibuat lebih ringkas
            val compact = t.line3 == null
            val d = b.root.resources.displayMetrics.density
            val sz = ((if (compact) 48 else 64) * d).toInt()
            b.thumbBox.layoutParams.let {
                if (it.width != sz) {
                    it.width = sz
                    it.height = sz
                    b.thumbBox.layoutParams = it
                }
            }
            b.root.minimumHeight = ((if (compact) 56 else 72) * d).toInt()
            load(b.img, t, true)
            b.title.text = t.title
            b.sub.text = t.sub
            b.sub.visibility = if (t.sub == null) View.GONE else View.VISIBLE
            b.line2.text = t.line2
            b.line2.visibility = if (t.line2 == null) View.GONE else View.VISIBLE
            b.line3.text = t.line3
            b.line3.visibility = if (t.line3 == null) View.GONE else View.VISIBLE
            b.play.visibility = if (t.item?.isVideo == true) View.VISIBLE else View.GONE
            b.check.visibility = if (sel) View.VISIBLE else View.GONE
            b.root.setBackgroundColor(if (sel) 0x552F6FED else 0)
            b.root.setOnClickListener { onClick(holder.bindingAdapterPosition, t) }
            b.root.setOnLongClickListener {
                onLong?.invoke(holder.bindingAdapterPosition, t)
                onLong != null
            }
            return
        }
        val h = holder as VH
        val b = h.b
        val lp = b.root.layoutParams
        if (cell > 0) {
            if (lp == null || lp.width != cell || lp.height != cell) b.root.layoutParams = RecyclerView.LayoutParams(cell, cell)
        } else if (lp == null || lp.width != ViewGroup.LayoutParams.MATCH_PARENT || lp.height != ViewGroup.LayoutParams.WRAP_CONTENT) {
            b.root.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val m = t.item
        load(b.img, t, Prefs.squareThumbs)
        b.labels.visibility = if (t.title == null) View.GONE else View.VISIBLE
        b.title.text = t.title
        b.sub.text = t.sub
        b.sub.visibility = if (t.sub == null) View.GONE else View.VISIBLE
        b.play.visibility = if (m?.isVideo == true) View.VISIBLE else View.GONE
        b.selOverlay.visibility = if (sel) View.VISIBLE else View.GONE
        b.check.visibility = if (sel) View.VISIBLE else View.GONE
        b.root.setOnClickListener { onClick(h.bindingAdapterPosition, t) }
        b.root.setOnLongClickListener {
            onLong?.invoke(h.bindingAdapterPosition, t)
            onLong != null
        }
    }

    override fun onViewRecycled(h: RecyclerView.ViewHolder) {
        when (h) {
            is VH -> Glide.with(h.b.img).clear(h.b.img)
            is RowVH -> Glide.with(h.b.img).clear(h.b.img)
            is StackVH -> h.b.stack.clear()
            is GridVH -> h.b.mosaic.clear()
        }
    }
}
