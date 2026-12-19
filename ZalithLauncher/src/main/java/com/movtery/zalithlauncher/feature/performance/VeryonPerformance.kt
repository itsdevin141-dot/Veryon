package com.movtery.zalithlauncher.feature.performance

import android.app.Activity
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.movtery.zalithlauncher.feature.studio.VeryonStudio
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.setting.AllStaticSettings

/**
 * Runtime governor for the Veryon performance features:
 *
 *  - Frame Pacing Controller     (configures the native pacing in veryon_perf.c)
 *  - Dynamic Resolution Scaling  (watches the frame time, lowers/raises the render scale)
 *  - Thermal Throttle Detector   (caps the render scale before the system throttles the CPU/GPU)
 *
 * The user's "Resolution ratio" setting is treated as the *maximum* quality. Changes made here
 * are runtime-only and are never written to the settings file.
 */
object VeryonPerformance {
    private const val TAG = "VeryonPerf"

    private const val TICK_MS = 1000L
    private const val MIN_RATIO = 50
    private const val STEP_DOWN = 10
    private const val STEP_UP = 5
    private const val QUANTUM = 5
    private const val MIN_CHANGE_INTERVAL_MS = 3000L
    private const val MIN_UP_INTERVAL_MS = 8000L
    private const val TARGET_FPS_CAP = 60f

    /** Resolution cap per thermal level (index = level), as a fraction of the user's ratio. */
    private val THERMAL_FACTOR = floatArrayOf(1.00f, 0.85f, 0.70f, 0.55f)

    private val handler = Handler(Looper.getMainLooper())

    @Volatile private var running = false
    private var activity: Activity? = null
    private var refreshSurface: Runnable? = null
    private var thermal: ThermalMonitor? = null

    private var targetFps = TARGET_FPS_CAP
    private var baseRatio = 100
    private var currentRatio = 100
    private var lastChangeMs = 0L
    private var lastUpMs = 0L
    private var lowStreak = 0
    private var highStreak = 0
    private var lastFrameTotal = 0L

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            runCatching { onTick() }.onFailure { Log.w(TAG, "tick failed", it) }
            handler.postDelayed(this, TICK_MS)
        }
    }

    /**
     * @param refreshSurface called on the main thread after the render scale changed so that the
     *                       game surface is resized (e.g. `binding.mainGameRenderView::refreshSize`).
     */
    @JvmStatic
    fun start(activity: Activity, refreshSurface: Runnable) {
        stop()

        val hz = activity.windowManager.defaultDisplay?.refreshRate ?: 60f
        targetFps = minOf(hz, TARGET_FPS_CAP)

        // Frame pacing lives in native code and is independent of the governor loop.
        VeryonNative.configure(AllSettings.framePacing.getValue(), hz)

        activity.runOnUiThread { applyBoosts(activity) }

        val dynamic = AllSettings.dynamicResolution.getValue()
        val thermalGuard = AllSettings.thermalGuard.getValue()
        if (!dynamic && !thermalGuard) return

        this.activity = activity
        this.refreshSurface = refreshSurface
        this.thermal = if (thermalGuard) ThermalMonitor(activity.applicationContext) else null

        baseRatio = AllSettings.resolutionRatio.getValue()
        currentRatio = baseRatio
        lastChangeMs = 0L
        lastUpMs = SystemClock.elapsedRealtime()
        lowStreak = 0
        highStreak = 0
        lastFrameTotal = VeryonNative.frameTotal()

        running = true
        handler.postDelayed(tick, TICK_MS * 3) // let the game finish loading first
        Log.i(TAG, "started: dynamic=$dynamic thermal=$thermalGuard base=$baseRatio% target=${targetFps}fps")
    }

    /** Sustained performance mode (less throttling) and the highest refresh rate of the current screen size. */
    private fun applyBoosts(a: Activity) {
        val p = a.getSharedPreferences("veryon_studio", Context.MODE_PRIVATE)
        if (p.getBoolean("boost_sustained", true) && Build.VERSION.SDK_INT >= 24)
            runCatching { a.window.setSustainedPerformanceMode(true) }
        if (p.getBoolean("boost_refresh", true)) runCatching {
            val d = a.windowManager.defaultDisplay
            val cur = d.mode
            val best = d.supportedModes
                .filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
                .maxByOrNull { it.refreshRate }
            if (best != null) {
                val lp = a.window.attributes
                lp.preferredDisplayModeId = best.modeId
                a.window.attributes = lp
            }
        }
    }

    private fun fixedWindow() = activity?.let { VeryonStudio.gameResolution(it) != null } == true

    @JvmStatic
    fun stop() {
        if (!running && activity == null) return
        running = false
        handler.removeCallbacks(tick)
        // hand the user's own ratio back and resize the surface to match (on the main thread)
        if (currentRatio != baseRatio && !fixedWindow()) {
            currentRatio = baseRatio
            AllStaticSettings.scaleFactor = baseRatio / 100f
            refreshSurface?.let { handler.post(it) }
        }
        activity = null
        refreshSurface = null
        thermal = null
    }

    private fun onTick() {
        if (fixedWindow()) return // a custom window size is fixed: no render-scale changes
        val now = SystemClock.elapsedRealtime()

        // The user moved the resolution slider by hand: that is the new maximum.
        val userRatio = AllSettings.resolutionRatio.getValue()
        if (userRatio != baseRatio) {
            baseRatio = userRatio
            currentRatio = userRatio
            lowStreak = 0
            highStreak = 0
        }

        val floor = minOf(baseRatio, MIN_RATIO)
        val level = thermal?.poll() ?: 0
        val thermalCap = quantize((baseRatio * THERMAL_FACTOR[level.coerceIn(0, 3)]).toInt())
            .coerceIn(floor, baseRatio)

        var desired = currentRatio

        if (AllSettings.dynamicResolution.getValue()) {
            val total = VeryonNative.frameTotal()
            val framesPresented = total != lastFrameTotal
            lastFrameTotal = total
            val avgUs = VeryonNative.avgFrameTimeUs()

            // No new frames = menu, loading or app in background: nothing to judge.
            if (framesPresented && avgUs > 0) {
                val fps = 1_000_000f / avgUs
                when {
                    fps < targetFps * 0.90f -> { lowStreak++; highStreak = 0 }
                    fps >= targetFps * 0.97f -> { highStreak++; lowStreak = 0 }
                    else -> { lowStreak = 0; highStreak = 0 }
                }
                if (lowStreak >= 2) {
                    desired = currentRatio - STEP_DOWN
                    lowStreak = 0
                } else if (highStreak >= 8 && now - lastUpMs >= MIN_UP_INTERVAL_MS) {
                    desired = currentRatio + STEP_UP
                    highStreak = 0
                }
            }
        } else {
            // thermal guard only: sit at the cap (and come back up when it cools down)
            desired = thermalCap
        }

        desired = quantize(desired).coerceIn(floor, thermalCap)

        if (desired == currentRatio) return
        val overheating = currentRatio > thermalCap
        if (!overheating && now - lastChangeMs < MIN_CHANGE_INTERVAL_MS) return

        if (desired > currentRatio) lastUpMs = now
        lastChangeMs = now
        apply(desired)
    }

    private fun apply(ratio: Int) {
        Log.i(TAG, "render scale $currentRatio% -> $ratio%")
        currentRatio = ratio
        AllStaticSettings.scaleFactor = ratio / 100f
        val refresh = refreshSurface ?: return
        // refreshSize() touches the surface: it must run on the main thread (the handler already is)
        refresh.run()
    }

    private fun quantize(value: Int) = (value / QUANTUM) * QUANTUM
}
