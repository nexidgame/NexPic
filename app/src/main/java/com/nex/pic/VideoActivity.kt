package com.nex.pic

import android.content.ClipData
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.ColorStateList
import android.graphics.Color
import android.content.res.Configuration
import android.media.AudioManager
import android.os.SystemClock
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.provider.Settings
import android.view.ViewConfiguration
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.roundToInt
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import android.view.View
import android.widget.FrameLayout
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.view.MenuItemCompat
import androidx.core.view.ViewCompat
import androidx.core.view.forEach
import androidx.core.view.updatePadding
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.appbar.MaterialToolbar

class VideoActivity : BaseActivity() {

    private var barsShown = false
    private var mc: MediaController? = null
    private var topBar: View? = null
    private var sharePanel: View? = null
    private val ops by lazy { MediaOps(this) }
    private var seekText: TextView? = null
    private var volPanel: LevelIndicator? = null
    private var brightPanel: LevelIndicator? = null
    private val hideOverlay = Runnable {
        seekText?.visibility = View.GONE
        volPanel?.visibility = View.GONE
        brightPanel?.visibility = View.GONE
    }
    private var lastSeekAt = 0L

    // state gestur geser (khusus video)
    private var gDownX = 0f
    private var gDownY = 0f
    private var gMode = 0 // 0 belum ditentukan, 1 volume, 2 kecerahan, 3 durasi, 4 diabaikan
    private var gMoved = false
    private var gStartVol = 0f
    private var gStartBright = 0.5f
    private var gStartPos = 0
    private var gSeekTarget = -1

    // Video diputar layar penuh tanpa bilah sistem (berlaku juga saat "Foto/video otomatis dibuka" tidak dicentang).
    // Saat layar diketuk, bilah atas (status) dan navigasi bawah muncul bersama kontrol; ketuk lagi untuk menyembunyikan.
    override fun hideStatusNow() = Prefs.hideStatusBar || !barsShown
    override fun hideNavNow() = !barsShown

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        val vv = VideoView(this)
        root.addView(
            vv,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER)
        )
        val uri = intent.data
        if (uri == null) {
            setContentView(root)
            finish()
            return
        }
        setupAuto(root, vv)
        vv.setVideoURI(uri)
        vv.setOnPreparedListener { vv.start() }
        vv.setOnErrorListener { _, _, _ ->
            toast(R.string.error)
            true
        }
    }

    private fun setupAuto(root: FrameLayout, vv: VideoView) {
        // pengait kontrol: tinggi berhenti tepat di atas bilah navigasi supaya kontrol tidak tertutup
        val anchor = View(this)
        root.addView(anchor, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        setContentView(root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, w ->
            val nav = w.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.navigationBars()).bottom
            val lp = anchor.layoutParams as FrameLayout.LayoutParams
            if (lp.bottomMargin != nav) {
                lp.bottomMargin = nav
                anchor.layoutParams = lp
            }
            val bars = w.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            topBar?.updatePadding(left = bars.left, top = bars.top, right = bars.right)
            w
        }
        // Jendela kontrol memegang fokus dan bawaannya menelan tombol kembali (cuma menutup kontrol).
        // Di sini tombol kembali langsung menutup pemutar, baik saat play maupun pause.
        val act = this
        val c = object : MediaController(this) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK || event.keyCode == KeyEvent.KEYCODE_ESCAPE) {
                    if (event.action == KeyEvent.ACTION_UP) {
                        hide()
                        act.finish()
                    }
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }
        c.setMediaPlayer(vv)
        c.setAnchorView(anchor)
        mc = c
        // ketukan ditangani sendiri: bilah sistem + kontrol tampil/sembunyi bersamaan
        setupOverlay(root)
        setupTopBar(root, uri = intent.data!!)
        vv.setOnTouchListener { _, e ->
            onVideoTouch(e, vv)
            true
        }
        // video habis diputar: mode "Foto/video otomatis dibuka" langsung keluar ke daftar album;
        // selain itu bilah + kontrol muncul supaya bisa diputar ulang
        vv.setOnCompletionListener { if (Prefs.autoOpen) finish() else setBars(true) }
        // tombol/gestur kembali (saat play maupun pause) -> langsung keluar, tanpa menutup kontrol dulu
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (closeSharePanel()) return
                mc?.hide()
                finish()
            }
        })
    }

    /**
     * Tampilkan kontrol, lalu buat jendelanya tidak menerima fokus. Jendela MediaController bawaan memegang fokus
     * dan menelan tombol kembali (hanya menutup kontrol), jadi kembali harus dua kali. Tanpa fokus, tombol kembali
     * sampai ke aktivitas dan langsung keluar; sentuhan pada tombol kontrol tetap berfungsi.
     */
    private fun showControls() {
        val c = mc ?: return
        c.show(0)
        val decor = c.rootView
        val lp = decor.layoutParams as? WindowManager.LayoutParams ?: return
        if (lp.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE == 0) {
            lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            try {
                windowManager.updateViewLayout(decor, lp)
            } catch (e: Exception) {
            }
        }
    }

    /**
     * Bilah atas (muncul bersamaan dengan bilah sistem + kontrol saat layar diketuk):
     * kembali, nama video, putar layar, bagikan. Berlaku di mode "Foto/video otomatis dibuka" aktif maupun tidak.
     */
    private fun setupTopBar(root: FrameLayout, uri: android.net.Uri) {
        val bar = layoutInflater.inflate(R.layout.view_video_bar, root, false)
        root.addView(
            bar,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP)
        )
        bar.alpha = 0f
        bar.visibility = View.GONE
        topBar = bar
        val tb = bar.findViewById<MaterialToolbar>(R.id.videoToolbar)
        val item = MediaRepo.fromUri(this, uri)
        tb.title = intent.getStringExtra("name") ?: item.name
        tb.setNavigationOnClickListener {
            mc?.hide()
            finish()
        }
        tb.inflateMenu(R.menu.menu_video)
        val white = ColorStateList.valueOf(Color.WHITE)
        tb.menu.forEach { MenuItemCompat.setIconTintList(it, white) }
        tb.setOnMenuItemClickListener {
            when (it.itemId) {
                R.id.action_orient -> {
                    val land = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                    requestedOrientation = if (land) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    else ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                }
                R.id.action_share -> openSharePanel(root, item)
            }
            true
        }
    }

    /** Menutup panel berbagi bila sedang terbuka; true bila ada yang ditutup. */
    private fun closeSharePanel(): Boolean {
        val p = sharePanel ?: return false
        sharePanel = null
        (p.parent as? android.view.ViewGroup)?.removeView(p)
        return true
    }

    /** Panel berbagi ditempel di dalam layar (bukan jendela popup). Selalu ada jalan keluar ke menu berbagi sistem. */
    private fun openSharePanel(root: FrameLayout, item: MediaItem) {
        // ketuk di luar panel menghapus view-nya tanpa mengosongkan sharePanel, jadi cek apakah masih terpasang
        if (sharePanel?.isAttachedToWindow == true) {
            closeSharePanel()
            return
        }
        sharePanel = null
        val rows = try { ops.shareRows(listOf(item)) } catch (e: Exception) { emptyList() }
        if (rows.isEmpty()) {
            systemShare(item)
            return
        }
        val d = resources.displayMetrics.density
        val bar = topBar
        val wrapped = rows.map { r -> PopupPanel.Row(r.icon, r.label, r.color) { sharePanel = null; r.onClick() } } +
            PopupPanel.Row(PopupPanel.tinted(this, R.drawable.ic_share, Color.WHITE), getString(R.string.share_more)) {
                sharePanel = null
                systemShare(item)
            }
        try {
            sharePanel = PopupPanel.inline(
                this, root, wrapped,
                top = (bar?.height ?: 0) + (4 * d).toInt(),
                end = (bar?.paddingRight ?: 0) + (8 * d).toInt()
            )
        } catch (e: Exception) {
            systemShare(item)
        }
    }

    /** Menu berbagi bawaan sistem: dipakai bila daftar aplikasi kosong atau sebagai pilihan "Lainnya". */
    private fun systemShare(item: MediaItem) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = if (item.mime.startsWith("video")) item.mime else "video/*"
            putExtra(Intent.EXTRA_STREAM, item.uri)
            clipData = ClipData.newRawUri(null, item.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(Intent.createChooser(send, getString(R.string.share)))
        } catch (e: Exception) {
            toast(R.string.no_app)
        }
    }

    private fun fadeTopBar(show: Boolean) {
        val v = topBar ?: return
        v.animate().cancel()
        if (show) {
            v.visibility = View.VISIBLE
            v.animate().alpha(1f).setDuration(150).start()
        } else {
            v.animate().alpha(0f).setDuration(150).withEndAction { v.visibility = View.GONE }.start()
        }
    }

    private fun anyGesture() = Prefs.swipeVolume || Prefs.swipeBrightness || Prefs.swipeSeek

    private fun setupOverlay(root: FrameLayout) {
        val d = resources.displayMetrics.density
        // teks durasi di tengah layar: posisi besar, selisih waktu di bawahnya
        val st = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 44f
            gravity = Gravity.CENTER
            setShadowLayer(10f, 0f, 2f, 0xCC000000.toInt())
            visibility = View.GONE
        }
        root.addView(
            st,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        )
        seekText = st
        // panel volume di kiri layar, panel kecerahan di kanan layar
        val vp = LevelIndicator(this, R.drawable.ic_ov_volume).apply { visibility = View.GONE }
        volPanel = vp
        root.addView(
            vp,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.START or Gravity.CENTER_VERTICAL)
                .apply { marginStart = (24 * d).toInt() }
        )
        val bp = LevelIndicator(this, R.drawable.ic_ov_brightness).apply { visibility = View.GONE }
        brightPanel = bp
        root.addView(
            bp,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.END or Gravity.CENTER_VERTICAL)
                .apply { marginEnd = (24 * d).toInt() }
        )
    }

    private fun showSeek(pos: Int, diff: Int) {
        val tv = seekText ?: return
        tv.removeCallbacks(hideOverlay)
        val sign = if (diff >= 0) "+" else "-"
        val sb = SpannableStringBuilder()
        sb.append(fmt(pos))
        sb.append("\n")
        val b = sb.length
        sb.append("[").append(sign).append(fmt(abs(diff))).append("]")
        sb.setSpan(RelativeSizeSpan(0.55f), b, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        tv.text = sb
        tv.visibility = View.VISIBLE
    }

    private fun showLevel(panel: LevelIndicator?, percent: Int, label: String) {
        val p = panel ?: return
        seekText?.removeCallbacks(hideOverlay)
        p.label = label
        p.percent = percent
        p.visibility = View.VISIBLE
    }

    private fun hideOverlaySoon(delay: Long) {
        val host = seekText ?: return
        host.removeCallbacks(hideOverlay)
        host.postDelayed(hideOverlay, delay)
    }

    private fun fmt(ms: Int): String {
        val t = ms / 1000
        val h = t / 3600
        val m = (t % 3600) / 60
        val s = t % 60
        return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%02d:%02d", m, s)
    }

    /**
     * Gestur khusus video (semua default nonaktif di Setelan > Menu tampilan):
     * - geser vertikal sisi kanan = volume (panel di kiri), sisi kiri = kecerahan (panel di kanan)
     * - geser horizontal = maju/mundur video langsung saat jari menempel (1 menit lebar layar potret, 2 menit lanskap)
     * Bila semua gestur nonaktif, ketukan tetap menampilkan/menyembunyikan bilah seperti biasa.
     */
    private fun onVideoTouch(e: MotionEvent, vv: VideoView) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                gDownX = e.x
                gDownY = e.y
                gMode = 0
                gMoved = false
                gSeekTarget = -1
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                gMode = 4
                gMoved = true
                gSeekTarget = -1
                hideOverlaySoon(0)
            }
            MotionEvent.ACTION_MOVE -> if (anyGesture() && gMode != 4) handleMove(e, vv)
            MotionEvent.ACTION_UP -> {
                if (gMode == 3 && gSeekTarget >= 0) vv.seekTo(gSeekTarget)
                val tap = if (anyGesture()) !gMoved else true
                if (tap) setBars(!barsShown)
                hideOverlaySoon(600)
                gMode = 0
            }
            MotionEvent.ACTION_CANCEL -> {
                gMode = 0
                gSeekTarget = -1
                hideOverlaySoon(0)
            }
        }
    }

    private fun handleMove(e: MotionEvent, vv: VideoView) {
        val dx = e.x - gDownX
        val dy = e.y - gDownY
        if (gMode == 0) {
            val slop = ViewConfiguration.get(this).scaledTouchSlop
            if (abs(dx) < slop && abs(dy) < slop) return
            gMoved = true
            // vertikal: sisi kiri = kecerahan (2), sisi kanan = volume (1); horizontal = durasi (3)
            gMode = if (abs(dy) > abs(dx)) {
                val left = gDownX < vv.width / 2f
                if (left && Prefs.swipeBrightness) 2 else if (!left && Prefs.swipeVolume) 1 else 4
            } else if (Prefs.swipeSeek) 3 else 4
            when (gMode) {
                1 -> {
                    val am = getSystemService(AUDIO_SERVICE) as AudioManager
                    gStartVol = am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
                }
                2 -> {
                    val cur = window.attributes.screenBrightness
                    gStartBright = if (cur >= 0f) cur else try {
                        Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
                    } catch (ex: Exception) {
                        0.5f
                    }
                }
                3 -> gStartPos = vv.currentPosition
            }
        }
        val frac = -dy / (vv.height * 0.7f)
        when (gMode) {
            1 -> {
                val am = getSystemService(AUDIO_SERVICE) as AudioManager
                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                val v = (gStartVol + frac * max).coerceIn(0f, max.toFloat())
                try {
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, v.roundToInt(), 0)
                } catch (ex: Exception) {
                }
                showLevel(volPanel, (v / max * 100).roundToInt(), v.roundToInt().toString())
            }
            2 -> {
                val b = (gStartBright + frac).coerceIn(0.01f, 1f)
                val lp = window.attributes
                lp.screenBrightness = b
                window.attributes = lp
                showLevel(brightPanel, (b * 100).roundToInt(), (b * 15).roundToInt().toString())
            }
            3 -> {
                val dur = vv.duration
                if (dur <= 0) return
                // lebar layar penuh = 1 menit (potret) atau 2 menit (lanskap)
                val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                val range = if (landscape) 120_000 else 60_000
                val delta = (dx / vv.width * range).toInt()
                gSeekTarget = (gStartPos + delta).coerceIn(0, dur)
                // pindah posisi langsung saat jari masih menempel (dibatasi ~10x per detik)
                val now = SystemClock.uptimeMillis()
                if (now - lastSeekAt >= 100) {
                    lastSeekAt = now
                    vv.seekTo(gSeekTarget)
                }
                showSeek(gSeekTarget, gSeekTarget - gStartPos)
            }
        }
    }

    private fun setBars(show: Boolean) {
        barsShown = show
        if (!show) closeSharePanel()
        applySystemBars()
        fadeTopBar(show)
        if (show) showControls() else mc?.hide()
        // pasang ulang sebentar kemudian: setelah rotasi/jendela kontrol, sistem kadang mengabaikan perintah pertama
        window.decorView.postDelayed({ if (!isDestroyed && barsShown == show) applySystemBars() }, 250)
    }

    // rotasi ditangani sendiri (tanpa membuat ulang aktivitas): terapkan ulang bilah sistem, kontrol, dan padding bilah atas
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        closeSharePanel()
        window.decorView.post {
            if (isDestroyed) return@post
            ViewCompat.requestApplyInsets(window.decorView)
            applySystemBars()
            if (barsShown) showControls()
        }
        window.decorView.postDelayed({ if (!isDestroyed) applySystemBars() }, 300)
    }

    override fun onResume() {
        super.onResume()
        if (barsShown) window.decorView.post { showControls() }
    }

    override fun onDestroy() {
        // kecerahan hasil gestur hanya berlaku di layar pemutar; kembalikan ke pengaturan sistem
        val lp = window.attributes
        lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = lp
        super.onDestroy()
    }

    override fun onPause() {
        super.onPause()
        mc?.hide()
    }
}
