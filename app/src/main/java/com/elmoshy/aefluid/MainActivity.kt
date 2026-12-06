package com.elmoshy.aefluid

import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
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
import com.elmoshy.aefluid.particles.ParticleSettings
import com.elmoshy.aefluid.particles.ParticleUi
import com.elmoshy.aefluid.particles.ParticleView
import com.elmoshy.aefluid.silk.SilkSettings
import com.elmoshy.aefluid.silk.SilkUi
import com.elmoshy.aefluid.silk.SilkView
import com.elmoshy.aefluid.storage.Store
import com.elmoshy.aefluid.ui.ControlUi
import com.elmoshy.aefluid.ui.HomeView
import com.elmoshy.aefluid.wallpaper.WallpaperSettingsActivity

/** Hosts the start menu and one world at a time: 0 Home, 1 Fluid, 2 Particles, 3 Silk. */
class MainActivity : Activity(), SensorEventListener {
    private lateinit var store: Store
    private lateinit var root: FrameLayout
    private val settings = FluidSettings()
    private val pSettings = ParticleSettings()
    private val sSettings = SilkSettings()
    private lateinit var worlds: SharedPreferences

    private var screen = 0
    private var current: View? = null
    private var fluidView: FluidView? = null
    private var controls: ControlUi? = null
    private var particleView: ParticleView? = null
    private var particleUi: ParticleUi? = null
    private var silkView: SilkView? = null
    private var silkUi: SilkUi? = null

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
        store.loadLast()?.let { settings.load(it) }   // Auto Save: resume the last Fluid look
        store.loadMisc(settings)
        sensors = getSystemService(SENSOR_SERVICE) as? SensorManager
        worlds = getSharedPreferences("worlds", MODE_PRIVATE)
        pSettings.load(worlds)
        sSettings.load(worlds)
        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        setContentView(root)
        showHome()
    }

    // ---- screens ----
    private fun show(v: View) {
        current?.let { root.removeView(it) }
        current = v
        root.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun leaveWorld() {
        if (screen == 1) {
            store.saveLast(settings.toPreset("last"))
            store.saveMisc(settings)
            fluidView?.onPause()
            fluidView = null; controls = null
        }
        if (screen == 2) {
            pSettings.save(worlds)
            particleView?.onPause()
            particleView = null; particleUi = null
        }
        if (screen == 3) {
            sSettings.save(worlds)
            silkView?.onPause()
            silkView = null; silkUi = null
        }
    }

    private fun showHome() {
        leaveWorld()
        screen = 0
        show(HomeView(this, { openWorld(it) }, { startActivity(Intent(this, WallpaperSettingsActivity::class.java)) }))
    }

    private fun openWorld(i: Int) {
        when (i) {
            0 -> openFluid()
            1 -> openParticles()
            else -> openSilk()
        }
    }

    private fun openFluid() {
        screen = 1
        val box = FrameLayout(this)
        val fv = FluidView(this, settings)
        box.addView(fv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val ui = ControlUi(this, settings, store, fv)
        ui.onHome = { showHome() }
        ui.attach(box)
        fluidView = fv; controls = ui
        show(box)
    }

    private fun openParticles() {
        screen = 2
        val box = FrameLayout(this)
        val pv = ParticleView(this, pSettings)
        box.addView(pv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val ui = ParticleUi(this, pSettings, pv, worlds)
        ui.onHome = { showHome() }
        ui.attach(box)
        particleView = pv; particleUi = ui
        show(box)
    }

    private fun openSilk() {
        screen = 3
        val box = FrameLayout(this)
        val sv = SilkView(this, sSettings)
        box.addView(sv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val ui = SilkUi(this, sSettings, sv, worlds)
        ui.onHome = { showHome() }
        ui.attach(box)
        silkView = sv; silkUi = ui
        show(box)
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        when (screen) {
            1 -> if (controls?.handleBack() != true) showHome()
            2 -> if (particleUi?.handleBack() != true) showHome()
            3 -> if (silkUi?.handleBack() != true) showHome()
            else -> super.onBackPressed()
        }
    }

    // ---- lifecycle ----
    override fun onResume() {
        super.onResume()
        when (screen) {
            1 -> { fluidView?.onResume(); controls?.wake() }
            2 -> { particleView?.onResume(); particleUi?.wake() }
            3 -> { silkView?.onResume(); silkUi?.wake() }
        }
        sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sensors?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    override fun onPause() {
        store.saveLast(settings.toPreset("last"))
        store.saveMisc(settings)
        sensors?.unregisterListener(this)
        fluidView?.onPause()
        particleView?.onPause()
        silkView?.onPause()
        pSettings.save(worlds)
        sSettings.save(worlds)
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            immersive()
            controls?.wake()
            particleUi?.wake()
            silkUi?.wake()
        }
    }

    // ---- tilt gravity (Fluid) ----
    @Suppress("DEPRECATION")
    private fun rotation(): Int =
        if (Build.VERSION.SDK_INT >= 30) (display?.rotation ?: 0) else windowManager.defaultDisplay.rotation

    override fun onSensorChanged(e: SensorEvent) {
        if (screen != 1 || settings.tilt <= 0f) return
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
