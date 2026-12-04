package com.elmoshy.aefluid.ui

import android.app.Activity
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Small translucent camera button at the top right of every world. Saves the drawing (without any UI) as a PNG. */
object Snapshot {
    fun attachButton(a: Activity, root: FrameLayout, target: SurfaceView, say: (String) -> Unit) {
        val d = a.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        val flashView = View(a).apply { setBackgroundColor(Color.WHITE); alpha = 0f }
        root.addView(flashView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val circle = View(a).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#26FFFFFF"))
                setStroke(dp(1), Color.parseColor("#33FFFFFF"))
            }
        }
        val btn = FrameLayout(a).apply {
            alpha = 0.7f
            addView(circle, FrameLayout.LayoutParams(dp(36), dp(36), Gravity.CENTER))
            addView(IconView(a, IconView.Kind.CAMERA), FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                flashView.alpha = 0.5f
                flashView.postDelayed({ flashView.alpha = 0f }, 140)
                save(a, target, say)
            }
        }
        root.addView(btn, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP or Gravity.END).apply { topMargin = dp(36); rightMargin = dp(10) })
    }

    private fun save(a: Activity, target: SurfaceView, say: (String) -> Unit) {
        if (target.width <= 0 || target.height <= 0) { say("Nothing to save yet"); return }
        val bmp = Bitmap.createBitmap(target.width, target.height, Bitmap.Config.ARGB_8888)
        try {
            PixelCopy.request(target, bmp, PixelCopy.OnPixelCopyFinishedListener { result ->
                if (result != PixelCopy.SUCCESS) { say("Could not capture"); return@OnPixelCopyFinishedListener }
                Thread {
                    val where = write(a, bmp)
                    bmp.recycle()
                    a.runOnUiThread { say(if (where != null) "Saved to $where" else "Could not save") }
                }.start()
            }, Handler(Looper.getMainLooper()))
        } catch (e: Exception) {
            say("Could not capture")
        }
    }

    private fun write(a: Activity, bmp: Bitmap): String? {
        return try {
            val name = "AEFluid_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".png"
            if (Build.VERSION.SDK_INT >= 29) {
                val cv = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/AEFluid")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val res = a.contentResolver
                val uri = res.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: return null
                res.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                cv.clear()
                cv.put(MediaStore.Images.Media.IS_PENDING, 0)
                res.update(uri, cv, null, null)
                "Pictures/AEFluid"
            } else {
                val dir = a.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: return null
                dir.mkdirs()
                FileOutputStream(File(dir, name)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                "the app pictures folder"
            }
        } catch (e: Exception) {
            null
        }
    }
}
