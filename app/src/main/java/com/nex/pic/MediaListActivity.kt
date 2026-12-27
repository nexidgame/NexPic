package com.nex.pic

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.nex.pic.databinding.ActivityListBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.max

class MediaListActivity : BaseActivity() {

    companion object {
        fun start(c: Context, bucket: Long = NO_BUCKET, from: Long = 0L, to: Long = Long.MAX_VALUE, title: String = "", favorites: Boolean = false) {
            val i = Intent(c, MediaListActivity::class.java)
                .putExtra("bucket", bucket).putExtra("from", from).putExtra("to", to).putExtra("title", title)
                .putExtra("fav", favorites)
            val main = c as? MainActivity
            val pick = main?.pick
            if (main != null && pick != null) main.openForPick(pick.putInto(i)) else c.startActivity(i)
        }
    }

    private lateinit var b: ActivityListBinding
    private lateinit var adapter: TileAdapter
    private val ops = MediaOps(this)
    private val exec = Executors.newSingleThreadExecutor()
    private var items: List<MediaItem> = emptyList()
    private var selected: Set<Long> = emptySet()
    private var bucket = NO_BUCKET
    private var from = 0L
    private var to = Long.MAX_VALUE
    private var title = ""
    private var fav = false
    private var pick: PickRequest? = null

    private val hasBucket get() = bucket != NO_BUCKET
    private val dateFmt by lazy { SimpleDateFormat("d MMM yyyy h.mm a", Locale.getDefault()) }
    private val labelFmt by lazy { SimpleDateFormat("d MMM yyyy", Locale.getDefault()) }
    private val asList get() = Prefs.mediaViewFor(sortKey) == "list"

    /** Kunci pengaturan per tempat: album "b<id folder>", momen "m<awal bulan>" (urutan dan Grid/Daftar disimpan terpisah). */
    private val sortKey get() = if (fav) "favorites" else if (hasBucket) "b$bucket" else "m$from"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityListBinding.inflate(layoutInflater)
        setContentView(b.root)
        setupBars(b.appBar, b.list)
        bucket = intent.getLongExtra("bucket", NO_BUCKET)
        from = intent.getLongExtra("from", 0L)
        to = intent.getLongExtra("to", Long.MAX_VALUE)
        title = intent.getStringExtra("title") ?: ""
        fav = intent.getBooleanExtra("fav", false)
        pick = PickRequest.fromExtras(intent)

        adapter = TileAdapter(
            onClick = { pos, t ->
                val p = pick
                when {
                    p != null && !p.multiple -> items.getOrNull(pos)?.let { deliver(listOf(it)) }
                    p != null || inSel() -> toggle(t.key)
                    else -> openViewer(pos, false)
                }
            },
            onLong = { _, t -> if (pick?.multiple != false) toggle(t.key) }
        )
        b.list.layoutManager = GridLayoutManager(this, 3)
        b.list.adapter = adapter
        setupGrid()
        FastScroller.attach(b.list) { scrollLabel(it) }

        b.toolbar.setNavigationOnClickListener { if (inSel()) clearSel() else finish() }
        b.toolbar.setOnMenuItemClickListener { onMenu(it.itemId) }
        renderToolbar()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (inSel()) clearSel() else finish()
            }
        })
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        setupGrid()
    }

    /** Grid (bawaan) atau daftar (thumbnail kecil + nama berkas + tanggal). */
    private fun setupGrid() {
        adapter.style = if (asList) 3 else 0
        val lm = b.list.layoutManager
        if (asList) {
            if (lm == null || lm.javaClass != LinearLayoutManager::class.java) b.list.layoutManager = LinearLayoutManager(this)
        } else {
            val spans = max(2, resources.configuration.screenWidthDp / Prefs.targetDp)
            if (lm is GridLayoutManager) lm.spanCount = spans else b.list.layoutManager = GridLayoutManager(this, spans)
        }
    }

    private fun tilesOf(l: List<MediaItem>): List<Tile> =
        if (asList) l.map { Tile(it.id, it.name, null, it, dateFmt.format(Date(it.dateModified))) }
        else l.map { Tile(it.id, null, null, it) }

    /** Teks gelembung fast scroller, mengikuti urutan yang sedang dipakai. */
    private fun scrollLabel(pos: Int): String? {
        val m = items.getOrNull(pos) ?: return null
        return when (MediaRepo.parseSort(Prefs.sortFor(sortKey)).first) {
            "date" -> labelFmt.format(Date(m.dateModified))
            "taken" -> labelFmt.format(Date(m.dateTaken))
            "size" -> android.text.format.Formatter.formatShortFileSize(this, m.size)
            else -> m.name.substringBeforeLast('.')
        }
    }

    private fun load() {
        exec.execute {
            val p = pick
            var src = MediaRepo.load(this, if (hasBucket) bucket else null, from, to, p?.videos ?: Prefs.includeVideos)
            if (p != null) src = src.filter { p.accepts(it) }
            val l = MediaRepo.sortMedia(if (fav) src.filter { it.id in Prefs.favoriteIds } else src, Prefs.sortFor(sortKey))
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                if (l.isEmpty()) {
                    finish()
                    return@runOnUiThread
                }
                items = l
                selected = selected.filter { id -> l.any { it.id == id } }.toSet()
                adapter.tiles = tilesOf(l)
                adapter.selected = selected
                renderToolbar()
            }
        }
    }

    private fun renderToolbar() {
        b.toolbar.menu.clear()
        if (pick != null) {
            renderPickToolbar()
            return
        }
        if (inSel()) {
            b.toolbar.setNavigationIcon(R.drawable.ic_arrow_back)
            b.toolbar.title = getString(R.string.sel_fmt, selected.size, items.size)
            b.toolbar.inflateMenu(R.menu.menu_select)
            // Favorit: di layar biasa tersedia "Favorit"; di layar Favorit tersedia "Hapus dari favorit"
            b.toolbar.menu.findItem(R.id.action_favorite)?.isVisible = !fav
            b.toolbar.menu.findItem(R.id.action_unfavorite)?.isVisible = fav
            // saat yang dipilih hanya video: tanpa Favorit, Sunting, Pilih sebagai, Tampilkan di peta
            val sel = selectedItems()
            if (sel.isNotEmpty() && sel.all { it.isVideo }) {
                listOf(
                    R.id.action_favorite, R.id.action_unfavorite, R.id.action_edit,
                    R.id.action_set_as, R.id.action_show_map
                ).forEach { b.toolbar.menu.findItem(it)?.isVisible = false }
            }
            // saat semua dipilih: menu titik tiga hanya "Pindahkan ke", "Salin ke", "Ganti nama", "Hapus Semua"
            val allSel = selected.isNotEmpty() && selected.size >= items.size
            b.toolbar.menu.findItem(R.id.action_delete_all)?.isVisible = allSel
            if (allSel) {
                listOf(
                    R.id.action_favorite, R.id.action_unfavorite, R.id.action_edit, R.id.action_set_as,
                    R.id.action_show_map, R.id.action_details, R.id.action_select_all
                ).forEach { b.toolbar.menu.findItem(it)?.isVisible = false }
            }
            // di daftar momen: tidak ada "Ganti nama" sama sekali
            if (!hasBucket && !fav) b.toolbar.menu.findItem(R.id.action_rename)?.isVisible = false
        } else {
            b.toolbar.setNavigationIcon(R.drawable.ic_arrow_back)
            b.toolbar.title = "$title (${items.size})"
            b.toolbar.inflateMenu(R.menu.menu_list)
            // sembunyikan / kecualikan / ganti nama hanya untuk album (bukan momen)
            listOf(R.id.action_hide, R.id.action_exclude, R.id.action_rename_folder).forEach {
                b.toolbar.menu.findItem(it)?.isVisible = hasBucket
            }
        }
        val tap: (() -> Unit)? = if (inSel()) ({ toggleAll() }) else null
        tintBar(b.toolbar)
        setTitleTap(b.toolbar, tap)
    }

    /** Mode memilih untuk aplikasi lain: tanpa aksi ubah/hapus, hanya Urutkan, tampilan, dan "Pilih". */
    private fun renderPickToolbar() {
        b.toolbar.setNavigationIcon(R.drawable.ic_arrow_back)
        if (selected.isEmpty()) {
            b.toolbar.title = "$title (${items.size})"
            b.toolbar.inflateMenu(R.menu.menu_list)
            val menu = b.toolbar.menu
            for (i in 0 until menu.size()) {
                val m = menu.getItem(i)
                m.isVisible = m.itemId == R.id.action_sort || m.itemId == R.id.action_view_mode
            }
        } else {
            b.toolbar.title = getString(R.string.sel_fmt, selected.size, items.size)
            b.toolbar.menu.add(R.string.pick_done).apply {
                setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
                setOnMenuItemClickListener {
                    deliver(selectedItems())
                    true
                }
            }
        }
        tintBar(b.toolbar)
        setTitleTap(b.toolbar, null)
    }

    /** Kirim media terpilih ke aplikasi pemanggil, beserta izin baca sementara. */
    private fun deliver(list: List<MediaItem>) {
        val first = list.firstOrNull() ?: return
        val out = Intent().setDataAndType(first.uri, first.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (pick?.multiple == true) {
            val clip = ClipData.newUri(contentResolver, first.name, first.uri)
            list.drop(1).forEach { clip.addItem(ClipData.Item(it.uri)) }
            out.clipData = clip
        }
        setResult(RESULT_OK, out)
        finish()
    }

    private fun anchor(id: Int): View = b.toolbar.findViewById<View>(id) ?: b.toolbar

    // true bila mode pilih aktif; tetap aktif walau tidak ada yang terpilih setelah "batalkan semua" (0/N)
    private var keepSel = false
    private fun inSel() = selected.isNotEmpty() || keepSel

    private fun toggle(key: Long) {
        keepSel = false
        selected = if (key in selected) selected - key else selected + key
        adapter.selected = selected
        renderToolbar()
    }

    // ketuk angka di kiri atas saat mode pilih: pilih semua, ketuk lagi: batalkan semua
    private fun toggleAll() {
        if (selected.size >= items.size) deselectAll() else selectAll()
    }

    private fun deselectAll() {
        selected = emptySet()
        keepSel = true
        adapter.selected = selected
        renderToolbar()
    }

    private fun selectAll() {
        selected = items.map { it.id }.toSet()
        adapter.selected = selected
        renderToolbar()
    }

    private fun clearSel() {
        keepSel = false
        selected = emptySet()
        adapter.selected = selected
        renderToolbar()
    }

    private fun openViewer(pos: Int, autoplay: Boolean) {
        val m = items.getOrNull(pos)
        if (!autoplay && Prefs.autoOpen && m != null && m.isVideo) {
            // "Foto/video otomatis dibuka": video langsung diputar tanpa lewat penampil
            startActivity(Intent(this, VideoActivity::class.java).setData(m.uri).putExtra("name", m.name))
            return
        }
        ViewerActivity.start(this, bucket, from, to, pos, autoplay, sortKey, fav)
    }

    private fun selectedItems() = items.filter { it.id in selected }

    /** Item yang dipakai aksi: yang dipilih, atau seluruh isi folder bila tidak ada pilihan. */
    private fun targets() = if (selected.isEmpty()) items else selectedItems()

    private fun afterOp() {
        keepSel = false
        selected = emptySet()
        load()
    }

    private fun onMenu(id: Int): Boolean {
        if (keepSel && selected.isEmpty() && id != R.id.action_select_all) return true
        when (id) {
            R.id.action_sort -> sortMenu(
                b.toolbar.findViewById<View>(R.id.action_sort) ?: b.toolbar,
                listOf("name" to R.string.sort_name, "date" to R.string.sort_date, "taken" to R.string.sort_taken, "size" to R.string.sort_size),
                Prefs.sortFor(sortKey)
            ) {
                Prefs.setSortFor(sortKey, it)
                load()
            }
            R.id.action_slideshow -> openViewer(0, true)
            R.id.action_view_mode -> viewModePopup(
                listOf("grid" to R.string.view_grid, "list" to R.string.view_list),
                Prefs.mediaViewFor(sortKey), false,
                { Prefs.setMediaViewFor(sortKey, it) }
            ) {
                setupGrid()
                adapter.tiles = tilesOf(items)
                b.list.scrollToPosition(0)
            }
            R.id.action_select_all -> selectAll()
            R.id.action_hide -> {
                Prefs.addHidden(bucket, title)
                toast(R.string.hidden_done)
                finish()
            }
            R.id.action_exclude -> MaterialAlertDialogBuilder(this)
                .setTitle(R.string.exclude)
                .setMessage(title)
                .setPositiveButton(R.string.ok) { _, _ ->
                    Prefs.addExcluded(bucket, title)
                    toast(R.string.excluded_done)
                    finish()
                }
                .setNegativeButton(R.string.cancel, null).show()
            R.id.action_rename_folder -> inputDialog(R.string.rename, title) { n ->
                ops.renameFolder(items, n) { finish() }
            }
            R.id.action_fix_date -> ops.fixDate(targets()) { afterOp() }
            // ---- aksi untuk item terpilih ----
            R.id.action_share -> ops.share(selectedItems(), anchor(R.id.action_share))
            R.id.action_delete -> ops.confirmDelete(anchor(R.id.action_delete), selectedItems()) { afterOp() }
            R.id.action_delete_all -> ops.confirmDelete(b.toolbar, selectedItems()) { afterOp() }
            R.id.rot_left -> ops.rotate(selectedItems(), 270) { afterOp() }
            R.id.rot_right -> ops.rotate(selectedItems(), 90) { afterOp() }
            R.id.rot_180 -> ops.rotate(selectedItems(), 180) { afterOp() }
            R.id.action_move -> ops.transfer(selectedItems(), true) { afterOp() }
            R.id.action_copy -> ops.transfer(selectedItems(), false) { afterOp() }
            R.id.action_details -> ops.details(selectedItems())
            R.id.action_favorite -> {
                val ids = selected
                Prefs.addFavorites(ids)
                toast(getString(R.string.favorite_added_fmt, ids.size))
                clearSel()
            }
            R.id.action_unfavorite -> {
                val ids = selected
                Prefs.removeFavorites(ids)
                toast(getString(R.string.favorite_removed_fmt, ids.size))
                afterOp()
            }
            R.id.action_edit -> single()?.let { editItem(it) }
            R.id.action_set_as -> single()?.let { ops.setAs(it, b.toolbar) }
            R.id.action_show_map -> single()?.let { ops.locate(it) }
            R.id.action_rename -> {
                val sel = selectedItems()
                if (sel.size == 1) {
                    val m = sel[0]
                    inputDialog(R.string.rename, m.name.substringBeforeLast('.')) { n -> ops.rename(m, n) { afterOp() } }
                } else if (sel.size > 1) {
                    patternDialog(sel[0].name.substringBeforeLast('.')) { p -> ops.renameMany(sel, p) { afterOp() } }
                }
            }
        }
        return true
    }

    private fun single(): MediaItem? {
        val s = selectedItems()
        if (s.size != 1) {
            toast(R.string.pick_one)
            return null
        }
        return s[0]
    }
}
