package com.nex.pic

import android.graphics.Color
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
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class VideoActivity : BaseActivity() {

    private var barsShown = false
    private var mc: MediaController? = null

    // "Foto/video otomatis dibuka": video langsung diputar layar penuh tanpa bilah sistem.
    // Saat layar diketuk, bilah atas (status) dan navigasi bawah muncul bersama kontrol; ketuk lagi untuk menyembunyikan.
    override fun hideStatusNow() = Prefs.hideStatusBar || (Prefs.autoOpen && !barsShown)
    override fun hideNavNow() = Prefs.autoOpen && !barsShown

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
        if (Prefs.autoOpen) setupAuto(root, vv) else {
            setContentView(root)
            val c = MediaController(this)
            c.setAnchorView(vv)
            vv.setMediaController(c)
        }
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
        vv.setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_UP) setBars(!barsShown)
            true
        }
        // video habis diputar -> langsung keluar kembali ke daftar album
        vv.setOnCompletionListener { finish() }
        // tombol/gestur kembali (saat play maupun pause) -> langsung keluar, tanpa menutup kontrol dulu
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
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

    private fun setBars(show: Boolean) {
        barsShown = show
        applySystemBars()
        if (show) showControls() else mc?.hide()
    }

    override fun onResume() {
        super.onResume()
        if (barsShown) window.decorView.post { showControls() }
    }

    override fun onPause() {
        super.onPause()
        mc?.hide()
    }
}
