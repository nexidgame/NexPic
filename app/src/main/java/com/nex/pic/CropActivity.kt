package com.nex.pic

import android.app.WallpaperManager
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.button.MaterialButton
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

/** Potong foto yang diminta aplikasi lain (com.android.camera.action.CROP). */
class CropActivity : BaseActivity() {

    private val exec = Executors.newSingleThreadExecutor()
    private var cropper: (() -> Bitmap?)? = null
    private var saving = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent.data
        // sebagian aplikasi mengirim gambarnya langsung di extra "data", tanpa uri
        @Suppress("DEPRECATION")
        val inline = intent.getParcelableExtra<Bitmap>("data")
        if (uri == null && inline == null) {
            finish()
            return
        }
        var ax = intent.getIntExtra("aspectX", 0)
        var ay = intent.getIntExtra("aspectY", 0)
        // tanpa rasio tetapi ada ukuran hasil: kotak potong mengikuti rasio ukuran itu (agar tidak gepeng)
        if (ax <= 0 || ay <= 0) {
            ax = intent.getIntExtra("outputX", 0)
            ay = intent.getIntExtra("outputY", 0)
        }
        val fixed = if (ax > 0 && ay > 0) WallpaperCropView(this) else null
        val free = if (fixed == null) CropImageView(this) else null
        val view: View = fixed ?: free!!

        val d = resources.displayMetrics.density
        val bar = LinearLayout(this).apply {
            gravity = Gravity.END
            setPadding((12 * d).toInt(), (8 * d).toInt(), (12 * d).toInt(), (8 * d).toInt())
        }
        fun button(text: Int, action: () -> Unit) = bar.addView(
            MaterialButton(this).apply {
                setText(text)
                setOnClickListener { action() }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { marginStart = (8 * d).toInt() }
        )
        button(R.string.cancel) { finish() }
        button(R.string.pick_done) { done() }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            addView(view, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(bar)
        }
        setContentView(root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, w ->
            val i = w.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(i.left, i.top, i.right, i.bottom)
            w
        }

        exec.execute {
            try {
                val bm = inline ?: ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri!!)) { dec, info, _ ->
                    dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val s = max(info.size.width, info.size.height)
                    if (s > 4096) dec.setTargetSampleSize(s / 4096 + 1)
                }
                runOnUiThread {
                    if (isDestroyed) return@runOnUiThread
                    if (fixed != null) {
                        fixed.setBitmap(bm, ax.toFloat() / ay)
                        cropper = { fixed.crop() }
                    } else {
                        free!!.setBitmap(bm)
                        cropper = { free.crop() }
                    }
                }
            } catch (e: Throwable) {
                runOnUiThread {
                    toast(R.string.error)
                    finish()
                }
            }
        }
    }

    private fun setAsWallpaper(bm: Bitmap) {
        exec.execute {
            val ok = try {
                WallpaperManager.getInstance(this).setBitmap(bm)
                true
            } catch (e: Throwable) {
                false
            }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                if (ok) {
                    toast(R.string.wp_done)
                    setResult(RESULT_OK)
                    finish()
                } else {
                    saving = false
                    toast(R.string.error)
                }
            }
        }
    }

    private fun done() {
        if (saving) return
        var out = cropper?.invoke() ?: return
        saving = true
        if (intent.getBooleanExtra("set-as-wallpaper", false) || intent.getBooleanExtra("setWallpaper", false)) {
            setAsWallpaper(out)
            return
        }
        val ow = intent.getIntExtra("outputX", 0)
        val oh = intent.getIntExtra("outputY", 0)
        if (ow > 0 && oh > 0) out = Bitmap.createScaledBitmap(out, ow, oh, true)
        @Suppress("DEPRECATION")
        val target = intent.getParcelableExtra<Uri>(MediaStore.EXTRA_OUTPUT)

        // hasil langsung lewat intent: dikecilkan agar tidak melewati batas ukuran Android
        if (target == null && intent.getBooleanExtra("return-data", false)) {
            val f = min(1f, 512f / max(out.width, out.height))
            val small = Bitmap.createScaledBitmap(out, max(1, (out.width * f).toInt()), max(1, (out.height * f).toInt()), true)
            setResult(RESULT_OK, Intent().putExtra("data", small))
            finish()
            return
        }
        val png = intent.getStringExtra("outputFormat")?.equals("PNG", true) == true
        val bm = out
        exec.execute {
            val saved: Uri? = try {
                val u = target ?: contentResolver.insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, "crop_${System.currentTimeMillis()}.${if (png) "png" else "jpg"}")
                        put(MediaStore.MediaColumns.MIME_TYPE, if (png) "image/png" else "image/jpeg")
                        put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/NexPic/")
                    }
                )
                u?.let {
                    contentResolver.openOutputStream(it, "wt")?.use { s ->
                        bm.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 95, s)
                        it
                    }
                }
            } catch (e: Exception) {
                null
            }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                if (saved != null) {
                    val res = Intent().setData(saved)
                    if (target == null) res.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    setResult(RESULT_OK, res)
                    finish()
                } else {
                    saving = false
                    toast(R.string.error)
                }
            }
        }
    }
}
