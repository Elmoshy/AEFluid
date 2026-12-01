package com.elmoshy.aefluid

import android.app.Activity
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import com.elmoshy.aefluid.engine.FluidSettings
import com.elmoshy.aefluid.engine.FluidView
import com.elmoshy.aefluid.storage.Store
import com.elmoshy.aefluid.ui.ControlUi

class MainActivity : Activity() {
    private lateinit var fluidView: FluidView
    private lateinit var store: Store
    private lateinit var controls: ControlUi
    private val settings = FluidSettings()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        store = Store(this)
        store.loadLast()?.let { settings.load(it) }   // Auto Save: resume the last look
        fluidView = FluidView(this, settings)
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(fluidView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        controls = ControlUi(this, settings, store, fluidView)
        controls.attach(root)
        setContentView(root)
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        if (!controls.handleBack()) super.onBackPressed()
    }

    override fun onResume() { super.onResume(); fluidView.onResume(); controls.wake() }

    override fun onPause() {
        store.saveLast(settings.toPreset("last"))
        fluidView.onPause()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) { immersive(); controls.wake() }
    }

    private fun immersive() {
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let {
                it.hide(WindowInsets.Type.systemBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        }
    }
}
