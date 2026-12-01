package com.elmoshy.aefluid

import android.app.Activity
import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.view.Surface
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

class MainActivity : Activity(), SensorEventListener {
    private lateinit var fluidView: FluidView
    private lateinit var store: Store
    private lateinit var controls: ControlUi
    private val settings = FluidSettings()
    private var sensors: SensorManager? = null
    private var gx = 0f
    private var gy = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        store = Store(this)
        store.loadLast()?.let { settings.load(it) }   // Auto Save: resume the last look
        store.loadMisc(settings)
        sensors = getSystemService(SENSOR_SERVICE) as? SensorManager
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

    override fun onResume() {
        super.onResume()
        fluidView.onResume()
        controls.wake()
        sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sensors?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    override fun onPause() {
        store.saveLast(settings.toPreset("last"))
        store.saveMisc(settings)
        sensors?.unregisterListener(this)
        fluidView.onPause()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) { immersive(); controls.wake() }
    }

    @Suppress("DEPRECATION")
    private fun rotation(): Int =
        if (Build.VERSION.SDK_INT >= 30) (display?.rotation ?: 0) else windowManager.defaultDisplay.rotation

    /** Tilt gravity: the accelerometer tells which way is downhill on the screen. */
    override fun onSensorChanged(e: SensorEvent) {
        if (settings.tilt <= 0f) return
        val ax = e.values[0]
        val ay = e.values[1]
        val (sx, sy) = when (rotation()) {
            Surface.ROTATION_90 -> ay to -ax
            Surface.ROTATION_180 -> ax to ay
            Surface.ROTATION_270 -> -ay to ax
            else -> -ax to -ay
        }
        gx += (sx / 9.81f - gx) * 0.15f
        gy += (sy / 9.81f - gy) * 0.15f
        settings.gx = gx.coerceIn(-1f, 1f)
        settings.gy = gy.coerceIn(-1f, 1f)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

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
