package com.nex.pic

import android.Manifest
import android.app.KeyguardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.MediaStore
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.GravityCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.nex.pic.databinding.ActivityMainBinding
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.max

class MainActivity : BaseActivity() {

    private lateinit var b: ActivityMainBinding
    private lateinit var adapter: TileAdapter
    private val exec = Executors.newSingleThreadExecutor()
    private var all: List<MediaItem> = emptyList()
    private var momentMap: Map<Long, Moment> = emptyMap()
    private var mode = 0 // 0 = album, 1 = momen
    private var query = ""
    private var asked = false
    private val ops = MediaOps(this)
    private var selected: Set<Long> = emptySet()
    private var albumList: List<Album> = emptyList()
    private var horizontal = false

    /** Tidak null bila dibuka aplikasi lain untuk memilih media. */
    var pick: PickRequest? = null
        private set
    private val pickLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK) {
            val u = r.data?.data
            // aplikasi pemanggil meminta foto dipotong dulu (extra "crop")
            if (u != null && intent.hasExtra("crop") && r.data?.type?.startsWith("image") == true) {
                cropLauncher.launch(Intent(this, CropActivity::class.java).putExtras(intent).setData(u))
            } else {
                setResult(RESULT_OK, r.data)
                finish()
            }
        }
    }
    private val cropLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK) {
            setResult(RESULT_OK, r.data)
            finish()
        }
    }

    fun openForPick(i: Intent) = pickLauncher.launch(i)

    // ---- Penjelajah: penjelajah folder penyimpanan (relatif terhadap penyimpanan internal, "" = akar) ----
    private data class Entry(val rel: String, val name: String, val bucketId: Long?, val hasChildren: Boolean, val isSelf: Boolean)
    private var cwd = ""
    private var explorerMap: Map<Long, Entry> = emptyMap()
    private var explorerHasFiles = false
    private val explorer get() = mode == 0 && Prefs.albumExplorer
    private val labelFmt by lazy { SimpleDateFormat("d MMM yyyy", Locale.getDefault()) }
    private val dateFmt by lazy { SimpleDateFormat("d MMM yyyy h.mm a", Locale.getDefault()) }

    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh() }
    private val authLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK) {
            Session.unlockedAt = SystemClock.elapsedRealtime()
            b.drawer.visibility = View.VISIBLE
            refresh()
        } else finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)
        setupBars(b.appBar, b.list)
        pick = PickRequest.fromCaller(intent, contentResolver)

        adapter = TileAdapter(
            { _, t ->
                when {
                    !inSel() -> open(t)
                    canSelect(t) -> toggle(t.key)
                    else -> Unit
                }
            },
            { _, t -> if (canSelect(t)) toggle(t.key) }
        )
        b.list.adapter = adapter
        setupGrid()
        FastScroller.attach(b.list) { scrollLabel(it) }
        b.list.viewTreeObserver.addOnGlobalLayoutListener { fitCells() }

        b.toolbar.setNavigationOnClickListener { if (inSel()) clearSel() else b.drawer.open() }
        b.toolbar.setOnMenuItemClickListener { onMenu(it.itemId) }
        renderToolbar()
        b.nav.setCheckedItem(R.id.nav_albums)
        b.nav.setNavigationItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_albums -> switchMode(0)
                R.id.nav_moments -> switchMode(1)
                R.id.nav_favorites ->
                    if (Prefs.favoriteIds.isEmpty()) toast(R.string.favorite_empty)
                    else MediaListActivity.start(this, title = getString(R.string.favorites), favorites = true)
                R.id.nav_camera -> try {
                    startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
                } catch (e: Exception) {
                    toast(R.string.no_app)
                }
                R.id.nav_settings -> startActivity(Intent(this, SettingsActivity::class.java))
            }
            b.drawer.closeDrawers()
            item.itemId == R.id.nav_albums || item.itemId == R.id.nav_moments
        }
        b.btnGrant.setOnClickListener { permLauncher.launch(perms()) }

        if (pick == null && savedInstanceState == null && Prefs.lastAlbum && !Prefs.lock) {
            val last = Prefs.lastBucket
            val id = last.substringBefore('|').toLongOrNull()
            if (id != null) MediaListActivity.start(this, bucket = id, title = last.substringAfter('|'))
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    inSel() -> clearSel()
                    b.drawer.isDrawerOpen(GravityCompat.START) -> b.drawer.closeDrawers()
                    explorer && cwd.isNotEmpty() -> {
                        cwd = cwd.substringBeforeLast('/', "")
                        render()
                        b.list.scrollToPosition(0)
                    }
                    mode == 1 -> {
                        b.nav.setCheckedItem(R.id.nav_albums)
                        switchMode(0)
                    }
                    else -> finish()
                }
            }
        })
    }

    override fun onStart() {
        super.onStart()
        val km = getSystemService(KeyguardManager::class.java)
        val need = Prefs.lock && km.isDeviceSecure &&
            (Session.unlockedAt < 0 || SystemClock.elapsedRealtime() - Session.unlockedAt > 60_000)
        if (need) {
            b.drawer.visibility = View.INVISIBLE
            val i = km.createConfirmDeviceCredentialIntent(getString(R.string.app_name), getString(R.string.unlock))
            if (i != null) authLauncher.launch(i) else b.drawer.visibility = View.VISIBLE
        } else {
            b.drawer.visibility = View.VISIBLE
        }
    }

    override fun onResume() {
        super.onResume()
        setupGrid() // pengaturan "Navigasi horizontal"/ukuran thumbnail bisa berubah dari Setelan
        if (!hasPerm() && !asked) {
            asked = true
            permLauncher.launch(perms())
        }
        refresh()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) Session.unlockedAt = SystemClock.elapsedRealtime()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing && Prefs.clearOnExit) {
            val app = applicationContext
            com.bumptech.glide.Glide.get(app).clearMemory()
            Thread { com.bumptech.glide.Glide.get(app).clearDiskCache() }.start()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        setupGrid()
    }

    private fun perms(): Array<String> =
        if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)

    private fun hasPerm() = perms().all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }

    /** Grid vertikal (bawaan) atau, bila "Navigasi horizontal" aktif, baris tetap yang bergulir menyamping. */
    private fun setupGrid() {
        // album: default/ditumpuk/grid/daftar; momen: grid (tampilan lama) atau daftar
        val style = if (mode == 0) when (Prefs.albumView) { "stack" -> 1; "grid" -> 2; "list" -> 3; else -> 0 }
        else if (Prefs.momentView == "list") 3 else 0
        adapter.style = style
        if (style != 0) {
            // mode Ditumpuk / Grid / Daftar: selalu menggulir ke bawah
            horizontal = false
            adapter.cell = 0
            val wdp = resources.configuration.screenWidthDp
            val lm = b.list.layoutManager
            when (style) {
                3 -> if (lm == null || lm.javaClass != LinearLayoutManager::class.java) b.list.layoutManager = LinearLayoutManager(this)
                else -> {
                    // Ditumpuk dan Grid (kolase): 2 kolom, lebih banyak di layar lebar
                    val spans = max(2, wdp / 190)
                    if (lm !is GridLayoutManager || lm.orientation != RecyclerView.VERTICAL) b.list.layoutManager = GridLayoutManager(this, spans)
                    else lm.spanCount = spans
                }
            }
            return
        }
        val cur = b.list.layoutManager as? GridLayoutManager
        if (Prefs.albumHorizontal) {
            val land = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            val base = 4
            val rows = if (land) max(2, base - 2) else base
            if (!horizontal || cur == null || cur.orientation != RecyclerView.HORIZONTAL || cur.spanCount != rows) {
                // perkiraan awal; ukuran pasnya dihitung ulang di fitCells() setelah layout
                adapter.cell = (resources.displayMetrics.heightPixels * 0.88f / rows).toInt()
                b.list.layoutManager = GridLayoutManager(this, rows, RecyclerView.HORIZONTAL, false)
            }
            horizontal = true
        } else {
            val factor = if (mode == 0) 1.5f else 1.3f
            val spans = max(2, (resources.configuration.screenWidthDp / (Prefs.targetDp * factor)).toInt())
            if (horizontal || cur == null || cur.orientation != RecyclerView.VERTICAL) {
                adapter.cell = 0
                b.list.layoutManager = GridLayoutManager(this, spans)
            } else cur.spanCount = spans
            horizontal = false
        }
    }

    /** Grid horizontal: kotak persegi dengan sisi = tinggi area daftar dibagi jumlah baris. */
    private fun fitCells() {
        if (!horizontal) return
        val lm = b.list.layoutManager as? GridLayoutManager ?: return
        val avail = b.list.height - b.list.paddingTop - b.list.paddingBottom
        if (avail <= 0) return
        val c = avail / lm.spanCount
        if (c != adapter.cell) b.list.post { if (horizontal) adapter.cell = c }
    }

    /** Teks gelembung fast scroller, mengikuti urutan layar yang sedang dipakai. */
    private fun scrollLabel(pos: Int): String? {
        val t = adapter.tiles.getOrNull(pos) ?: return null
        if (mode != 0) return t.title // momen: nama bulan
        val key = if (explorer) explorerSortKey(explorerHasFiles) else albumSortKey()
        return when (MediaRepo.parseSort(key).first) {
            "date" -> if (explorer) t.line3 else albumList.getOrNull(pos)?.let { labelFmt.format(Date(it.latest)) }
            "taken" -> t.item?.let { labelFmt.format(Date(it.dateTaken)) }
            "size" -> t.item?.let { android.text.format.Formatter.formatShortFileSize(this, it.size) }
            "location" -> t.line2
            else -> t.title
        }
    }

    private fun refresh() {
        if (!hasPerm()) {
            showEmpty(R.string.need_perm, true)
            return
        }
        exec.execute {
            val p = pick
            val l = if (p == null) MediaRepo.load(this)
            else MediaRepo.load(this, withVideos = p.videos).filter { p.accepts(it) }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                all = l
                render()
            }
        }
    }

    private fun showEmpty(text: Int, grant: Boolean) {
        b.empty.visibility = View.VISIBLE
        b.emptyText.setText(text)
        b.btnGrant.visibility = if (grant) View.VISIBLE else View.GONE
        adapter.tiles = emptyList()
    }

    private fun render() {
        val tiles: List<Tile>
        if (mode == 0 && Prefs.albumExplorer) {
            tiles = explorerTiles()
        } else if (mode == 0) {
            albumList = MediaRepo.albums(this, all, albumSortKey(), query, Prefs.showHidden)
            tiles = albumList.map { Tile(it.id, it.name, it.count.toString(), it.cover, parentOf(it.path), dateFmt.format(Date(it.latest)), it.covers) }
            selected = selected.filter { id -> albumList.any { it.id == id } }.toSet()
        } else {
            val hidden = Prefs.hiddenIds
            val ms = MediaRepo.moments(if (Prefs.showHidden) all else all.filter { it.bucketId !in hidden })
            momentMap = ms.associateBy { it.from }
            val asList = Prefs.momentView == "list"
            tiles = ms.map { Tile(it.from, it.label, if (asList) null else it.count.toString(), it.cover) }
        }
        if (tiles.isEmpty()) showEmpty(R.string.empty, false)
        else {
            b.empty.visibility = View.GONE
            adapter.tiles = tiles
        }
        adapter.selected = selected
        renderToolbar()
    }

    /** Folder induk dari jalur relatif album: "/DCIM", atau "emulated/0" untuk yang langsung di penyimpanan internal. */
    private fun parentOf(path: String): String {
        val p = path.trimEnd('/').substringBeforeLast('/', "")
        return if (p.isEmpty()) "emulated/0" else "/$p"
    }

    private class Row(val tile: Tile, val entry: Entry, val cover: MediaItem?, val lastMod: Long, val rel: String, val name: String)

    /** Urutan layar Album (daftar folder): hanya Nama, Tanggal, Lokasi. */
    private fun albumSortKey(): String {
        val k = Prefs.albumSort
        return if (k.substringBefore('_') in setOf("name", "date", "location")) k else "name_asc"
    }

    /**
     * Urutan layar Penjelajah [cwd], disimpan per folder. Layar hanya berisi folder -> Nama/Tanggal/Lokasi;
     * layar yang punya foto/video langsung di folder itu -> Nama/Tanggal/Tanggal pengambilan/Ukuran.
     */
    private fun explorerSortKey(withFiles: Boolean): String {
        val k = Prefs.folderSortFor(cwd)
        val allowed = if (withFiles) setOf("name", "date", "taken", "size") else setOf("name", "date", "location")
        return if (k.substringBefore('_') in allowed) k else "name_asc"
    }

    private fun explorerSortOptions(): List<Pair<String, Int>> =
        if (explorerHasFiles) listOf("name" to R.string.sort_name, "date" to R.string.sort_date, "taken" to R.string.sort_taken, "size" to R.string.sort_size)
        else listOf("name" to R.string.sort_name, "date" to R.string.sort_date, "location" to R.string.sort_location)

    /**
     * Isi folder [cwd]: media langsung di folder itu (kotak pertama), subfolder tanpa media, lalu subfolder bermedia.
     * Tiap folder memakai aturan urutannya sendiri: sampul folder bermedia = media teratas menurut urutan folder itu
     * (yang diatur di dalamnya); sampul folder tanpa media = sampul subfolder pertama menurut urutan folder itu
     * (Nama/Tanggal/Lokasi), lalu subfolder itu memakai aturan miliknya sendiri, dan seterusnya.
     */
    private fun explorerTiles(): List<Tile> {
        val hidden = Prefs.hiddenIds
        val visible = all.filter { Prefs.showHidden || it.bucketId !in hidden }
        val byRel: Map<String, List<MediaItem>> = visible.groupBy { it.path.trimEnd('/') }
        // induk -> nama anak, hanya dari jalur yang berisi media (cepat, tanpa membaca isi penyimpanan)
        val mediaKids = HashMap<String, MutableSet<String>>()
        byRel.keys.forEach { p ->
            if (p.isEmpty()) return@forEach
            var parent = ""
            for (sg in p.split('/')) {
                mediaKids.getOrPut(parent) { java.util.TreeSet<String>(String.CASE_INSENSITIVE_ORDER) }.add(sg)
                parent = if (parent.isEmpty()) sg else "$parent/$sg"
            }
        }
        val root = android.os.Environment.getExternalStorageDirectory()
        fun subDirs(rel: String): List<String> {
            val names = java.util.TreeSet<String>(String.CASE_INSENSITIVE_ORDER)
            try {
                (if (rel.isEmpty()) root else File(root, rel)).listFiles()?.forEach { f ->
                    if (f.isDirectory && (Prefs.showHidden || !f.name.startsWith("."))) names.add(f.name)
                }
            } catch (e: Exception) {
            }
            mediaKids[rel]?.let { names.addAll(it) }
            return names.toList()
        }
        fun relOf(name: String) = if (cwd.isEmpty()) name else "$cwd/$name"

        // ada foto/video langsung di folder ini -> pilihan urutan lengkap; hanya subfolder -> nama/tanggal/lokasi
        val names = subDirs(cwd)
        val selfItems = byRel[cwd]
        explorerHasFiles = selfItems != null
        val (crit, desc) = MediaRepo.parseSort(explorerSortKey(explorerHasFiles))

        // tanggal folder: media terbaru di dalamnya; folder tanpa media memakai tanggal ubah folder
        val dateMemo = HashMap<String, Long>()
        fun dateOf(rel: String): Long = dateMemo.getOrPut(rel) {
            val d = byRel[rel]
            if (d != null) d.maxOf { it.dateModified }
            else try { File(root, rel).lastModified() } catch (e: Exception) { 0L }
        }
        // aturan urutan sebuah folder tanpa media (disimpan per folder)
        fun folderCrit(rel: String): Pair<String, Boolean> {
            val p = MediaRepo.parseSort(Prefs.folderSortFor(rel))
            return if (p.first in setOf("name", "date", "location")) p else ("name" to false)
        }

        val memo = HashMap<String, List<MediaItem>>()
        fun coverOf(rel: String, depth: Int): List<MediaItem> {
            memo[rel]?.let { return it }
            val direct = byRel[rel]
            val res: List<MediaItem> = when {
                // folder bermedia: urutan media folder itu sendiri
                direct != null -> MediaRepo.sortMedia(direct, Prefs.sortFor("b${direct.first().bucketId}")).take(4)
                depth > 12 -> emptyList()
                else -> {
                    // folder tanpa media: subfolder pertama menurut urutan folder ini
                    val (fc, fd) = folderCrit(rel)
                    val cands = (mediaKids[rel] ?: emptySet<String>()).map { n ->
                        val r = if (rel.isEmpty()) n else "$rel/$n"
                        Triple(n, r, coverOf(r, depth + 1))
                    }.filter { it.third.isNotEmpty() }
                    val c: Comparator<Triple<String, String, List<MediaItem>>> = when (fc) {
                        "date" -> compareBy<Triple<String, String, List<MediaItem>>> { dateOf(it.second) }
                        "location" -> Comparator { x, y -> MediaRepo.natural(x.second, y.second) }
                        else -> Comparator { x, y -> MediaRepo.natural(x.first, y.first) }
                    }
                    cands.minWithOrNull(if (fd) c.reversed() else c)?.third ?: emptyList()
                }
            }
            memo[rel] = res
            return res
        }

        var self: Row? = null
        val media = ArrayList<Row>()
        val folders = ArrayList<Row>()
        if (selfItems != null) {
            val f = selfItems.first()
            val name = MediaRepo.albumLabel(this, f)
            if (query.isBlank() || name.contains(query, ignoreCase = true)) {
                val cv = coverOf(cwd, 0)
                self = Row(
                    Tile(f.bucketId, name, selfItems.size.toString(), cv[0], parentOf(f.path), dateFmt.format(Date(selfItems.maxOf { it.dateModified })), cv),
                    Entry(cwd, name, f.bucketId, false, true), cv[0], dateOf(cwd), cwd, name
                )
            }
        }
        for (name in names) {
            if (query.isNotBlank() && !name.contains(query, ignoreCase = true)) continue
            val rel = relOf(name)
            val direct = byRel[rel]
            val cv = coverOf(rel, 0)
            val kids = subDirs(rel).isNotEmpty()
            if (direct != null) {
                media.add(Row(
                    Tile(direct.first().bucketId, name, direct.size.toString(), cv[0], parentOf("$rel/"), dateFmt.format(Date(direct.maxOf { it.dateModified })), cv),
                    Entry(rel, name, direct.first().bucketId, kids, false), cv[0], dateOf(rel), rel, name
                ))
            } else {
                val key = ("dir:$rel").hashCode().toLong()
                val lm = try { File(root, rel).lastModified() } catch (e: Exception) { 0L }
                folders.add(Row(
                    Tile(key, name, null, cv.firstOrNull(), parentOf("$rel/"), if (lm > 0) dateFmt.format(Date(lm)) else null, cv),
                    Entry(rel, name, null, kids, false), cv.firstOrNull(), lm, rel, name
                ))
            }
        }
        val cmp: Comparator<Row> = when (crit) {
            "date" -> Comparator { x, y -> x.lastMod.compareTo(y.lastMod) }
            "taken" -> Comparator { x, y -> (x.cover?.dateTaken ?: 0L).compareTo(y.cover?.dateTaken ?: 0L) }
            "size" -> Comparator { x, y -> (x.cover?.size ?: 0L).compareTo(y.cover?.size ?: 0L) }
            "location" -> Comparator { x, y -> MediaRepo.natural(x.rel, y.rel) }
            else -> Comparator { x, y -> MediaRepo.natural(x.name, y.name) }
        }
        val c = if (desc) cmp.reversed() else cmp
        // seperti video contoh: folder tanpa media dulu, lalu folder bermedia; masing-masing mengikuti urutan layar ini
        val rows = listOfNotNull(self) + folders.sortedWith(c) + media.sortedWith(c)
        explorerMap = rows.associate { it.tile.key to it.entry }
        // hanya folder yang punya media yang bisa dipilih; folder tanpa media tidak
        val bucketIds = rows.mapNotNull { it.entry.bucketId }.toSet()
        albumList = MediaRepo.albums(this, all, "name_asc", "", Prefs.showHidden).filter { it.id in bucketIds }
        selected = selected.filter { it in bucketIds }.toSet()
        return rows.map { it.tile }
    }

    private fun renderToolbar() {
        b.toolbar.menu.clear()
        if (inSel()) {
            b.toolbar.setNavigationIcon(R.drawable.ic_arrow_back)
            b.toolbar.title = getString(R.string.sel_fmt, selected.size, selectableKeys().size)
            b.toolbar.inflateMenu(R.menu.menu_album_select)
            if (mode == 0) {
                b.toolbar.menu.findItem(R.id.action_rename_folder)?.isVisible = selected.size == 1
                val allPinned = selected.all { it in Prefs.pinnedIds }
                b.toolbar.menu.findItem(R.id.action_pin)?.setTitle(if (allPinned) R.string.unpin_top else R.string.pin_top)
                // saat semua dipilih: menu titik tiga hanya "Kecualikan" dan "Hapus Semua"
                val allSel = selected.isNotEmpty() && selected.size >= selectableKeys().size
                b.toolbar.menu.findItem(R.id.action_delete_all)?.isVisible = allSel
                if (allSel) {
                    listOf(R.id.action_hide, R.id.action_pin, R.id.action_rename_folder, R.id.action_select_all)
                        .forEach { b.toolbar.menu.findItem(it)?.isVisible = false }
                }
            }
        } else {
            b.toolbar.setNavigationIcon(R.drawable.ic_menu)
            if (mode == 0) b.toolbar.title = if (explorer && cwd.isNotEmpty()) cwd.substringAfterLast('/') else getString(R.string.albums)
            else b.toolbar.setTitle(R.string.moments)
            b.toolbar.inflateMenu(R.menu.menu_main)
            b.toolbar.menu.findItem(R.id.action_show_hidden)?.isChecked = Prefs.showHidden
            b.toolbar.menu.findItem(R.id.action_sort)?.isVisible = mode == 0
        }
        val tap: (() -> Unit)? = if (inSel()) ({ toggleAll() }) else null
        tintBar(b.toolbar)
        setTitleTap(b.toolbar, tap)
    }

    // true bila mode pilih aktif; tetap aktif walau tidak ada yang terpilih setelah "batalkan semua" (0/N)
    private var keepSel = false
    private fun inSel() = selected.isNotEmpty() || keepSel

    private fun toggle(key: Long) {
        keepSel = false
        selected = if (key in selected) selected - key else selected + key
        adapter.selected = selected
        renderToolbar()
    }

    private fun clearSel() {
        keepSel = false
        selected = emptySet()
        adapter.selected = selected
        renderToolbar()
    }

    // ketuk angka di kiri atas saat mode pilih: pilih semua, ketuk lagi: batalkan semua
    private fun toggleAll() {
        if (selected.size >= selectableKeys().size) deselectAll() else selectAll()
    }

    private fun deselectAll() {
        selected = emptySet()
        keepSel = true
        adapter.selected = selected
        renderToolbar()
    }

    // kunci yang bisa dipilih: album (di Penjelajah hanya folder bermedia)
    private fun selectableKeys(): Set<Long> = albumList.map { it.id }.toSet()

    // daftar Momen tidak bisa dipilih; hanya album dan folder bermedia di Penjelajah
    private fun canSelect(t: Tile): Boolean = pick == null && mode == 0 && (if (explorer) explorerMap[t.key]?.bucketId != null else true)

    private fun selectedItems(): List<MediaItem> = all.filter { it.bucketId in selected }

    private fun selectAll() {
        selected = selectableKeys()
        adapter.selected = selected
        renderToolbar()
    }

    private fun selectedAlbums() = albumList.filter { it.id in selected }

    private fun switchMode(m: Int) {
        mode = m
        keepSel = false
        selected = emptySet()
        setupGrid()
        render()
    }

    private fun open(t: Tile) {
        if (mode == 0 && Prefs.albumExplorer) {
            val e = explorerMap[t.key] ?: return
            when {
                !e.isSelf && e.hasChildren -> {
                    cwd = e.rel
                    render()
                    b.list.scrollToPosition(0)
                }
                e.bucketId != null -> {
                    if (pick == null) Prefs.lastBucket = "${e.bucketId}|${e.name}"
                    MediaListActivity.start(this, bucket = e.bucketId, title = e.name)
                }
                else -> toast(R.string.empty)
            }
            return
        }
        if (mode == 0) {
            if (pick == null) Prefs.lastBucket = "${t.key}|${t.title ?: ""}"
            MediaListActivity.start(this, bucket = t.key, title = t.title ?: "")
        }
        else {
            val m = momentMap[t.key] ?: return
            MediaListActivity.start(this, from = m.from, to = m.to, title = m.label)
        }
    }

    private fun onMenu(id: Int): Boolean {
        if (keepSel && selected.isEmpty() && id != R.id.action_select_all) return true
        when (id) {
            R.id.action_search -> inputDialog(
                R.string.search, query,
                neutral = if (query.isNotEmpty()) R.string.clear_filter else null,
                onNeutral = {
                    query = ""
                    render()
                }
            ) {
                query = it
                render()
            }
            R.id.action_sort -> if (mode == 0 && Prefs.albumExplorer) sortMenu(
                b.toolbar.findViewById<View>(R.id.action_sort) ?: b.toolbar,
                explorerSortOptions(),
                explorerSortKey(explorerHasFiles)
            ) {
                Prefs.setFolderSortFor(cwd, it)
                render()
            } else sortMenu(
                b.toolbar.findViewById<View>(R.id.action_sort) ?: b.toolbar,
                listOf("name" to R.string.sort_name, "date" to R.string.sort_date, "location" to R.string.sort_location),
                albumSortKey()
            ) {
                Prefs.albumSort = it
                render()
            }
            R.id.action_view_mode -> if (mode == 0) viewModeDialog(false) {
                cwd = ""
                clearSel()
                setupGrid()
                render()
                b.list.scrollToPosition(0)
            } else viewModeDialog(true) {
                setupGrid()
                render()
                b.list.scrollToPosition(0)
            }
            R.id.action_show_hidden -> {
                Prefs.sp.edit().putBoolean("show_hidden", !Prefs.showHidden).apply()
                b.toolbar.menu.findItem(R.id.action_show_hidden)?.isChecked = Prefs.showHidden
                render()
            }
            R.id.action_refresh -> refresh()
            // ---- aksi untuk folder yang ditandai ----
            R.id.action_delete -> ops.confirmDelete(
                b.toolbar.findViewById<View>(R.id.action_delete) ?: b.toolbar,
                selectedItems()
            ) {
                clearSel()
                refresh()
            }
            R.id.action_select_all -> selectAll()
            R.id.action_delete_all -> ops.confirmDelete(
                b.toolbar,
                selectedItems()
            ) {
                clearSel()
                refresh()
            }
            R.id.action_hide -> {
                selectedAlbums().forEach { Prefs.addHidden(it.id, it.name) }
                toast(R.string.hidden_done)
                clearSel()
                render()
            }
            R.id.action_pin -> {
                Prefs.setPinned(selected, !selected.all { it in Prefs.pinnedIds })
                clearSel()
                render()
            }
            R.id.action_exclude -> {
                val sel = selectedAlbums()
                MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.exclude)
                    .setMessage(sel.joinToString(", ") { it.name })
                    .setPositiveButton(R.string.ok) { _, _ ->
                        sel.forEach { Prefs.addExcluded(it.id, it.name) }
                        toast(R.string.excluded_done)
                        clearSel()
                        refresh()
                    }
                    .setNegativeButton(R.string.cancel, null).show()
            }
            R.id.action_rename_folder -> selectedAlbums().singleOrNull()?.let { a ->
                inputDialog(R.string.rename, a.name) { n ->
                    ops.renameFolder(all.filter { it.bucketId == a.id }, n) {
                        clearSel()
                        refresh()
                    }
                }
            }
            R.id.action_settings -> startActivity(Intent(this, SettingsActivity::class.java))
        }
        return true
    }
}
