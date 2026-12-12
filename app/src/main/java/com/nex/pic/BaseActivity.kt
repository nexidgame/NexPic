package com.nex.pic

import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.widget.CompoundButton
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.radiobutton.MaterialRadioButton
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.Insets
import androidx.core.graphics.ColorUtils
import androidx.core.view.MenuItemCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.forEach
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updatePadding
import com.google.android.material.color.DynamicColors
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.nex.pic.databinding.DialogInputBinding
import com.nex.pic.databinding.DialogRenameBinding

object ThemeState { var version = 0 }
object Session { var unlockedAt = -1L }

abstract class BaseActivity : AppCompatActivity() {

    private var themeVer = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        themeVer = ThemeState.version
        applyNexTheme()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
    }

    override fun onResume() {
        super.onResume()
        if (themeVer != ThemeState.version) recreate()
        applySystemBars()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // dialog/menu bisa memunculkan kembali bilah sistem; terapkan ulang saat jendela kembali fokus
        if (hasFocus) applySystemBars()
    }

    /** Apakah bilah status harus disembunyikan sekarang. Penampil menambah kondisi tampilan penuh. */
    protected open fun hideStatusNow(): Boolean = Prefs.hideStatusBar

    /** Apakah bilah navigasi harus disembunyikan sekarang. Bawaan: tidak pernah. */
    protected open fun hideNavNow(): Boolean = false

    /** Menerapkan pengaturan "Sembunyikan bilah status" dan "Sembunyikan otomatis bilah navigasi". */
    protected fun applySystemBars() {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        val hideStatus = hideStatusNow()
        val hideNav = hideNavNow()
        val status = WindowInsetsCompat.Type.statusBars()
        val nav = WindowInsetsCompat.Type.navigationBars()
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hideStatus) c.hide(status) else c.show(status)
        if (hideNav) c.hide(nav) else c.show(nav)
    }

    private fun accentStyle(key: String): Int = when (key) {
        "navy" -> R.style.ThemeOverlay_NexPic_Navy
        "sky" -> R.style.ThemeOverlay_NexPic_Sky
        "teal" -> R.style.ThemeOverlay_NexPic_Teal
        "green" -> R.style.ThemeOverlay_NexPic_Green
        "lime" -> R.style.ThemeOverlay_NexPic_Lime
        "yellow" -> R.style.ThemeOverlay_NexPic_Yellow
        "orange" -> R.style.ThemeOverlay_NexPic_Orange
        "red" -> R.style.ThemeOverlay_NexPic_Red
        "rose" -> R.style.ThemeOverlay_NexPic_Rose
        "magenta" -> R.style.ThemeOverlay_NexPic_Magenta
        "purple" -> R.style.ThemeOverlay_NexPic_Purple
        "indigo" -> R.style.ThemeOverlay_NexPic_Indigo
        "brown" -> R.style.ThemeOverlay_NexPic_Brown
        "gray" -> R.style.ThemeOverlay_NexPic_Gray
        "slate" -> R.style.ThemeOverlay_NexPic_Slate
        "black" -> R.style.ThemeOverlay_NexPic_Black
        "pink" -> R.style.ThemeOverlay_NexPic_Pink
        "turquoise" -> R.style.ThemeOverlay_NexPic_Turquoise
        "emerald" -> R.style.ThemeOverlay_NexPic_Emerald
        "amber" -> R.style.ThemeOverlay_NexPic_Amber
        "ruby" -> R.style.ThemeOverlay_NexPic_Ruby
        "amethyst" -> R.style.ThemeOverlay_NexPic_Amethyst
        "petrol" -> R.style.ThemeOverlay_NexPic_Petrol
        else -> R.style.ThemeOverlay_NexPic_Blue
    }

    private fun surfaceStyle(key: String): Int = when (key) {
        "navy" -> R.style.ThemeOverlay_NexPic_Surface_Navy
        "sky" -> R.style.ThemeOverlay_NexPic_Surface_Sky
        "teal" -> R.style.ThemeOverlay_NexPic_Surface_Teal
        "green" -> R.style.ThemeOverlay_NexPic_Surface_Green
        "lime" -> R.style.ThemeOverlay_NexPic_Surface_Lime
        "yellow" -> R.style.ThemeOverlay_NexPic_Surface_Yellow
        "orange" -> R.style.ThemeOverlay_NexPic_Surface_Orange
        "red" -> R.style.ThemeOverlay_NexPic_Surface_Red
        "rose" -> R.style.ThemeOverlay_NexPic_Surface_Rose
        "magenta" -> R.style.ThemeOverlay_NexPic_Surface_Magenta
        "purple" -> R.style.ThemeOverlay_NexPic_Surface_Purple
        "indigo" -> R.style.ThemeOverlay_NexPic_Surface_Indigo
        "brown" -> R.style.ThemeOverlay_NexPic_Surface_Brown
        "gray" -> R.style.ThemeOverlay_NexPic_Surface_Gray
        "slate" -> R.style.ThemeOverlay_NexPic_Surface_Slate
        "black" -> R.style.ThemeOverlay_NexPic_Surface_Black
        "pink" -> R.style.ThemeOverlay_NexPic_Surface_Pink
        "turquoise" -> R.style.ThemeOverlay_NexPic_Surface_Turquoise
        "emerald" -> R.style.ThemeOverlay_NexPic_Surface_Emerald
        "amber" -> R.style.ThemeOverlay_NexPic_Surface_Amber
        "ruby" -> R.style.ThemeOverlay_NexPic_Surface_Ruby
        "amethyst" -> R.style.ThemeOverlay_NexPic_Surface_Amethyst
        "petrol" -> R.style.ThemeOverlay_NexPic_Surface_Petrol
        else -> R.style.ThemeOverlay_NexPic_Surface_Blue
    }

    private fun applyNexTheme() {
        if (Prefs.themeMode == "blue") {
            // Tema = Warna: latar/permukaan mengikuti warna tema; aksen ikut warna tema atau palet pilihan sendiri
            val accent = if (Prefs.paletteFollow) Prefs.themeColor else Prefs.palette
            theme.applyStyle(accentStyle(accent), true)
            theme.applyStyle(surfaceStyle(Prefs.themeColor), true)
            return
        }
        if (Prefs.dynamic && DynamicColors.isDynamicColorAvailable()) {
            DynamicColors.applyToActivityIfAvailable(this)
        } else {
            theme.applyStyle(accentStyle(Prefs.palette), true)
        }
        val night = when (Prefs.themeMode) {
            "dark" -> true
            "light" -> false
            else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
        if (night && Prefs.amoled) theme.applyStyle(R.style.ThemeOverlay_NexPic_Amoled, true)
    }

    /** Bilah atas melayang di atas daftar; daftar diberi padding setinggi bilah + inset sistem/cutout. */
    protected fun setupBars(appBar: View, list: View) {
        val blue = Prefs.themeMode == "blue"
        val surface = if (blue) themeBarColor() else MaterialColors.getColor(appBar, com.google.android.material.R.attr.colorSurface)
        appBar.setBackgroundColor(if (Prefs.translucent) ColorUtils.setAlphaComponent(surface, 0xCC) else surface)
        if (blue) (appBar as? ViewGroup)?.let { g ->
            val tb = (0 until g.childCount).map { g.getChildAt(it) }.filterIsInstance<MaterialToolbar>().firstOrNull()
            if (tb != null) g.post { tintBar(tb) }
        }
        (list as? ViewGroup)?.clipToPadding = false
        var inset = Insets.NONE
        val apply = {
            list.updatePadding(left = inset.left, top = appBar.height, right = inset.right, bottom = inset.bottom)
        }
        ViewCompat.setOnApplyWindowInsetsListener(appBar) { v, w ->
            inset = w.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.updatePadding(left = inset.left, top = inset.top, right = inset.right)
            apply()
            w
        }
        appBar.addOnLayoutChangeListener { _, _, t, _, b, _, ot, _, ob -> if (b - t != ob - ot) apply() }
    }

    /** Warna bilah atas pada Tema = Warna: persis warna tema yang dipilih di kotak warna. */
    private fun themeBarColor(): Int {
        val keys = resources.getStringArray(R.array.palette_values)
        val colors = resources.getStringArray(R.array.palette_colors)
        val i = keys.indexOf(Prefs.themeColor).let { if (it < 0) 0 else it }
        return Color.parseColor(colors[i])
    }

    /** Tema = Warna: judul & ikon bilah atas putih, atau gelap bila warna temanya terang (kuning, lime, pink muda). */
    protected fun tintBar(t: MaterialToolbar) {
        if (Prefs.themeMode != "blue") return
        val light = ColorUtils.calculateLuminance(themeBarColor()) > 0.45
        val ink = if (light) 0xFF1A1A1A.toInt() else Color.WHITE
        val tint = ColorStateList.valueOf(ink)
        t.setTitleTextColor(ink)
        t.setNavigationIconTint(ink)
        t.menu.forEach { MenuItemCompat.setIconTintList(it, tint) }
        t.overflowIcon?.mutate()?.setTint(ink)
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = light
    }

    // ketuk judul toolbar (mis. "3/26") saat mode pilih: pilih semua / batalkan semua; action null = nonaktif
    protected fun setTitleTap(t: MaterialToolbar, action: (() -> Unit)?) {
        val dp = resources.displayMetrics.density
        for (i in 0 until t.childCount) {
            val v = t.getChildAt(i)
            if (v is TextView) {
                v.setOnClickListener(if (action != null) View.OnClickListener { action() } else null)
                v.isClickable = action != null
                if (action != null) {
                    // area ketuk setinggi toolbar, efek sorot, dan segitiga di sudut kanan bawah (seperti QuickPic)
                    val tv = android.util.TypedValue()
                    theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
                    val ripple = androidx.core.content.ContextCompat.getDrawable(this, tv.resourceId)?.mutate()
                    val tri = androidx.core.content.ContextCompat.getDrawable(this, R.drawable.ic_title_corner)?.mutate()
                    tri?.setTint(v.currentTextColor)
                    val ds = listOfNotNull(ripple, tri).toTypedArray()
                    val layers = android.graphics.drawable.LayerDrawable(ds)
                    if (tri != null) {
                        val idx = ds.size - 1
                        val sz = (12 * dp).toInt()
                        layers.setLayerSize(idx, sz, sz)
                        layers.setLayerGravity(idx, android.view.Gravity.BOTTOM or android.view.Gravity.END)
                    }
                    v.background = layers
                    v.gravity = android.view.Gravity.CENTER_VERTICAL
                    if (theme.resolveAttribute(android.R.attr.actionBarSize, tv, true)) {
                        v.minHeight = android.util.TypedValue.complexToDimensionPixelSize(tv.data, resources.displayMetrics)
                    }
                    v.setPadding((4 * dp).toInt(), 0, (12 * dp).toInt(), 0)
                } else {
                    v.background = null
                    v.minHeight = 0
                    v.gravity = android.view.Gravity.START or android.view.Gravity.TOP
                    v.setPadding(0, 0, 0, 0)
                }
            }
        }
    }

    protected fun toast(@StringRes r: Int) = Toast.makeText(this, r, Toast.LENGTH_SHORT).show()
    protected fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    /**
     * Buka video di aplikasi lain (mis. MX Player, VLC) lewat daftar bawaan Android; di daftar itu
     * ada pilihan "Sekali ini saja" / "Selalu". Hanya untuk video.
     */
    protected fun openVideoWith(it: MediaItem) {
        if (!it.isVideo) {
            toast(R.string.video_only)
            return
        }
        val view = Intent(Intent.ACTION_VIEW)
            .setDataAndType(it.uri, if (it.mime.startsWith("video")) it.mime else "video/*")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            startActivity(view)
        } catch (e: Exception) {
            toast(R.string.no_app_found)
        }
    }

    /**
     * Ikon pensil: tampilkan daftar pilihan editor Android ("Sunting"), seperti QuickPic. Editor Nex Pic ikut
     * ada di daftar itu. Nama, jenis, dan folder dikirim sebagai extra supaya editor Nex Pic menyimpan salinan
     * di folder yang sama; aplikasi lain mengabaikannya.
     */
    protected fun editItem(it: MediaItem) {
        if (it.isVideo) {
            toast(R.string.images_only)
            return
        }
        val mime = if (it.mime.startsWith("image")) it.mime else "image/*"
        val edit = Intent(Intent.ACTION_EDIT).setDataAndType(it.uri, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .putExtra("name", it.name).putExtra("mime", it.mime).putExtra("path", it.path)
        try {
            startActivity(Intent.createChooser(edit, getString(R.string.editor_label)))
        } catch (e: Exception) {
            EditorActivity.start(this, it)
        }
    }

    protected fun inputDialog(
        @StringRes title: Int,
        initial: String,
        @StringRes neutral: Int? = null,
        onNeutral: (() -> Unit)? = null,
        onOk: (String) -> Unit
    ) {
        val v = DialogInputBinding.inflate(layoutInflater)
        v.input.setText(initial)
        // seluruh teks langsung terseleksi (ganti nama tinggal ketik nama baru)
        v.input.setSelectAllOnFocus(true)
        v.input.selectAll()
        val builder = MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setView(v.root)
            .setPositiveButton(R.string.ok) { _, _ -> onOk(v.input.text.toString().trim()) }
            .setNegativeButton(R.string.cancel, null)
        if (neutral != null) builder.setNeutralButton(neutral) { _, _ -> onNeutral?.invoke() }
        val dlg = builder.create()
        dlg.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        dlg.show()
        v.input.requestFocus()
        v.input.post { v.input.selectAll() }
    }

    /** Ganti nama banyak file: kolom pola + keterangan %Y %M %D %h %m %s. */
    protected fun patternDialog(initial: String, onOk: (String) -> Unit) {
        val v = DialogRenameBinding.inflate(layoutInflater)
        v.input.setText(initial)
        v.input.selectAll()
        val dlg = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.rename)
            .setView(v.root)
            .setPositiveButton(R.string.ok) { _, _ -> onOk(v.input.text.toString().trim()) }
            .setNegativeButton(R.string.cancel, null)
            .create()
        dlg.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        dlg.show()
        v.input.requestFocus()
        v.input.post { v.input.selectAll() }
    }

    /** Menu urutan: pilih item yang sama untuk membalik arah (↑ / ↓). */
    protected fun sortMenu(anchor: View, opts: List<Pair<String, Int>>, cur: String, pick: (String) -> Unit) {
        val parts = cur.split("_")
        val ck = parts.getOrElse(0) { "name" }
        val cd = parts.getOrElse(1) { "asc" }
        val pm = PopupMenu(this, anchor)
        opts.forEachIndexed { i, (k, res) ->
            val arrow = if (k == ck) (if (cd == "asc") "  ↑" else "  ↓") else ""
            pm.menu.add(0, i, i, getString(res) + arrow)
        }
        pm.setOnMenuItemClickListener {
            val k = opts[it.itemId].first
            pick(if (k == ck) k + "_" + (if (cd == "asc") "desc" else "asc") else k + "_" + (if (k == "name") "asc" else "desc"))
            true
        }
        pm.show()
    }

    /**
     * Popup "Mode penglihatan". Album: Default / Ditumpuk / Grid / Daftar + kotak centang Penjelajah.
     * Momen: hanya Grid / Daftar. Mode hanya mengubah daftar album/momen, bukan isi di dalamnya.
     */
    protected fun viewModeDialog(moments: Boolean, onChanged: () -> Unit) {
        if (moments) {
            viewModePopup(listOf("grid" to R.string.view_grid, "list" to R.string.view_list), Prefs.momentView, false,
                { Prefs.momentView = it }, onChanged)
        } else {
            viewModePopup(
                listOf(
                    "default" to R.string.view_default, "stack" to R.string.view_stack,
                    "grid" to R.string.view_grid, "list" to R.string.view_list
                ),
                Prefs.albumView, true, { Prefs.albumView = it }, onChanged
            )
        }
    }

    /** Popup kecil di kanan atas: pilihan mode (radio) dan, bila [explorer], kotak centang Penjelajah. */
    protected fun viewModePopup(
        modes: List<Pair<String, Int>>,
        current: String,
        explorer: Boolean,
        onPick: (String) -> Unit,
        onChanged: () -> Unit
    ) {
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val dlg = android.app.Dialog(this)
        dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(8))
        }
        val tv = TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
        val fg = MaterialColors.getColor(box, com.google.android.material.R.attr.colorOnSurface)
        fun row(label: Int, ctl: CompoundButton, click: () -> Unit) {
            ctl.isClickable = false
            ctl.isFocusable = false
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(48)
                setPadding(dp(20), 0, dp(12), 0)
                setBackgroundResource(tv.resourceId)
                setOnClickListener { click() }
            }
            r.addView(TextView(this).apply {
                setText(label)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                setTextColor(fg)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            r.addView(ctl)
            box.addView(r, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        modes.forEach { (k, res) ->
            row(res, MaterialRadioButton(this).apply { isChecked = current == k }) {
                onPick(k)
                dlg.dismiss()
                onChanged()
            }
        }
        if (explorer) row(R.string.view_explorer, MaterialCheckBox(this).apply { isChecked = Prefs.albumExplorer }) {
            Prefs.albumExplorer = !Prefs.albumExplorer
            dlg.dismiss()
            onChanged()
        }
        dlg.setContentView(box)
        dlg.window?.let { w ->
            w.setBackgroundDrawable(GradientDrawable().apply {
                setColor(MaterialColors.getColor(box, com.google.android.material.R.attr.colorSurfaceContainerHigh))
                cornerRadius = dp(12).toFloat()
            })
            w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            w.setGravity(Gravity.TOP or Gravity.END)
            val lp = w.attributes
            lp.x = dp(12)
            lp.y = dp(36)
            w.attributes = lp
        }
        dlg.show()
        dlg.window?.setLayout(dp(210), ViewGroup.LayoutParams.WRAP_CONTENT)
    }
}
