package com.nex.pic

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager

object Prefs {
    lateinit var sp: SharedPreferences

    fun init(c: Context) {
        sp = PreferenceManager.getDefaultSharedPreferences(c)
    }

    val themeMode: String get() = sp.getString("theme_mode", "system") ?: "system"
    val amoled: Boolean get() = sp.getBoolean("amoled", false)
    val dynamic: Boolean get() = sp.getBoolean("dynamic_color", true)
    val palette: String get() = sp.getString("palette", "blue") ?: "blue"
    /** Warna tema (satu dari 18 kotak warna): mewarnai latar dan permukaan saat Tema = Warna. */
    val themeColor: String get() = sp.getString("theme_color", "blue") ?: "blue"
    /** Warna aksen (tombol, sakelar) otomatis mengikuti warna tema. */
    val paletteFollow: Boolean get() = sp.getBoolean("palette_follow", true)
    val translucent: Boolean get() = sp.getBoolean("translucent", false)
    val lock: Boolean get() = sp.getBoolean("lock_app", false)
    val includeVideos: Boolean get() = sp.getBoolean("include_videos", true)
    val numericSort: Boolean get() = sp.getBoolean("numeric_sort", true)
    val squareThumbs: Boolean get() = sp.getBoolean("square_thumbs", true)
    val infoBar: Boolean get() = sp.getBoolean("info_bar", true)
    val slideInterval: Int get() = (sp.getString("slide_interval", "3") ?: "3").toIntOrNull() ?: 3
    val slideRandom: Boolean get() = sp.getBoolean("slide_random", false)
    val slideFade: Boolean get() = sp.getBoolean("slide_fade", true)
    /** Zoom dan geser halus: fling (momentum), zoom dianimasikan, pantulan di tepi. Default nonaktif. */
    val smoothZoom: Boolean get() = sp.getBoolean("smooth_zoom", false)
    val doubleTapZoom: Float get() = (sp.getString("double_tap_zoom", "2.5") ?: "2.5").toFloatOrNull() ?: 2.5f

    /** Mode tampilan daftar album: default | stack | grid | list. */
    var albumView: String
        get() = sp.getString("album_view", "default") ?: "default"
        set(v) = sp.edit().putString("album_view", v).apply()

    /** Mode tampilan daftar momen: grid | list. */
    var momentView: String
        get() = sp.getString("moment_view", "grid") ?: "grid"
        set(v) = sp.edit().putString("moment_view", v).apply()

    /** Mode tampilan isi album / isi momen: grid | list, disimpan per folder ("b<id>") dan per bulan ("m<awalBulan>"). */
    fun mediaViewFor(key: String): String = sp.getString("view_$key", null) ?: "grid"
    fun setMediaViewFor(key: String, v: String) = sp.edit().putString("view_$key", v).apply()

    /** Penjelajah: daftar album tampil sebagai penjelajah folder penyimpanan. */
    var albumExplorer: Boolean
        get() = sp.getBoolean("album_explorer", false)
        set(v) = sp.edit().putBoolean("album_explorer", v).apply()

    var albumSort: String
        get() = sp.getString("album_sort", "name_asc") ?: "name_asc"
        set(v) = sp.edit().putString("album_sort", v).apply()

    /**
     * Urutan daftar folder di Penjelajah, disimpan per layar: kunci = jalur relatif folder ("" = akar).
     * Format: name | date | taken | size | location, diikuti _asc / _desc.
     */
    fun folderSortFor(rel: String): String = sp.getString("sort_f$rel", null) ?: "name_asc"
    fun setFolderSortFor(rel: String, v: String) = sp.edit().putString("sort_f$rel", v).apply()

    var mediaSort: String
        get() = sp.getString("media_sort", "date_desc") ?: "date_desc"
        set(v) = sp.edit().putString("media_sort", v).apply()

    val showHidden: Boolean get() = sp.getBoolean("show_hidden", false)
    val lastAlbum: Boolean get() = sp.getBoolean("last_album", false)
    val tapSwap: Boolean get() = sp.getBoolean("tap_swap", false)
    val zoomButtons: Boolean get() = sp.getBoolean("zoom_buttons", true)
    /** Daftar album bergulir menyamping (kolom), bukan ke bawah. Default nonaktif. */
    val albumHorizontal: Boolean get() = sp.getBoolean("album_horizontal", false)
    /** Sembunyikan bilah status sistem di seluruh aplikasi. Default nonaktif. */
    val hideStatusBar: Boolean get() = sp.getBoolean("hide_status_bar", false)
    /** Foto langsung tampil layar penuh, video langsung diputar saat diketuk. Default nonaktif. */
    val autoOpen: Boolean get() = sp.getBoolean("auto_open_full", false)
    /** Sembunyikan otomatis bilah navigasi sistem saat foto tampilan penuh. Default aktif. */
    val autoHideNav: Boolean get() = sp.getBoolean("auto_hide_nav", true)
    /** Gestur khusus video (pemutar layar penuh). Semua default nonaktif. */
    val swipeVolume: Boolean get() = sp.getBoolean("swipe_volume", false)
    val swipeBrightness: Boolean get() = sp.getBoolean("swipe_brightness", false)
    val swipeSeek: Boolean get() = sp.getBoolean("swipe_seek", false)
    val clearOnExit: Boolean get() = sp.getBoolean("clear_on_exit", false)

    /** Urutan disimpan per folder: kunci "b<bucketId>" untuk album, "m<awalBulan>" untuk momen. */
    fun sortFor(key: String): String = sp.getString("sort_$key", null) ?: "date_desc"
    fun setSortFor(key: String, v: String) = sp.edit().putString("sort_$key", v).apply()

    /** Set "id|nama" untuk album tersembunyi dan folder yang dikecualikan. */
    private fun getSet(k: String): Set<String> = HashSet(sp.getStringSet(k, emptySet()) ?: emptySet())
    private fun ids(k: String): Set<Long> = getSet(k).mapNotNull { it.substringBefore('|').toLongOrNull() }.toSet()
    val hiddenIds: Set<Long> get() = ids("hidden_buckets")
    val excludedIds: Set<Long> get() = ids("excluded_buckets")
    val excludedEntries: List<String> get() = getSet("excluded_buckets").toList().sorted()
    fun addHidden(id: Long, name: String) = sp.edit().putStringSet("hidden_buckets", getSet("hidden_buckets") + "$id|$name").apply()
    fun addExcluded(id: Long, name: String) = sp.edit().putStringSet("excluded_buckets", getSet("excluded_buckets") + "$id|$name").apply()
    /** Favorit: kumpulan _ID MediaStore foto/video yang ditandai. */
    val favoriteIds: Set<Long> get() = ids("favorite_ids")
    fun addFavorites(keys: Set<Long>) =
        sp.edit().putStringSet("favorite_ids", getSet("favorite_ids") + keys.map { it.toString() }).apply()
    fun removeFavorites(keys: Set<Long>) =
        sp.edit().putStringSet("favorite_ids", getSet("favorite_ids").filter { it.toLongOrNull() !in keys }.toSet()).apply()
    val pinnedIds: Set<Long> get() = ids("pinned_buckets")
    fun setPinned(keys: Set<Long>, pin: Boolean) {
        val cur = getSet("pinned_buckets").filter { e -> e.substringBefore('|').toLongOrNull() !in keys }.toSet()
        sp.edit().putStringSet("pinned_buckets", if (pin) cur + keys.map { "$it|" } else cur).apply()
    }
    fun setExcluded(entries: Set<String>) = sp.edit().putStringSet("excluded_buckets", entries).apply()

    var lastBucket: String
        get() = sp.getString("last_bucket", "") ?: ""
        set(v) = sp.edit().putString("last_bucket", v).apply()

    /** Lebar target thumbnail (dp) untuk menghitung jumlah kolom (tetap, setara pilihan "Sedang" yang dulu). */
    val targetDp: Int = 120
}
