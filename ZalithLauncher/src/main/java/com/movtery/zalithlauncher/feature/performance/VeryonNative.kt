package com.movtery.zalithlauncher.feature.performance

import android.util.Log

/**
 * Bridge to the native helpers in `veryon_perf.c` (library `pojavexec`).
 * All calls are safe no-ops if the library cannot be linked.
 */
object VeryonNative {
    private const val TAG = "VeryonNative"

    private val available: Boolean = try {
        System.loadLibrary("pojavexec")
        true
    } catch (e: Throwable) {
        Log.w(TAG, "pojavexec not available, native performance helpers disabled", e)
        false
    }

    private external fun nativeConfigure(pacing: Boolean, displayHz: Float)
    private external fun nativeGetAvgFrameTimeUs(): Long
    private external fun nativeTakeWorstFrameTimeUs(): Long
    private external fun nativeGetFrameTotal(): Long

    /** Enables/disables frame pacing and tells the native side the display refresh rate. */
    fun configure(pacing: Boolean, displayHz: Float) {
        if (!available) return
        runCatching { nativeConfigure(pacing, displayHz) }
            .onFailure { Log.w(TAG, "configure failed", it) }
    }

    /** Smoothed time between two presented frames, in microseconds (0 = no data yet). */
    fun avgFrameTimeUs(): Long =
        if (available) runCatching { nativeGetAvgFrameTimeUs() }.getOrDefault(0L) else 0L

    /** Longest frame since the previous call, in microseconds. */
    fun takeWorstFrameTimeUs(): Long =
        if (available) runCatching { nativeTakeWorstFrameTimeUs() }.getOrDefault(0L) else 0L

    /** Number of frames presented so far. */
    fun frameTotal(): Long =
        if (available) runCatching { nativeGetFrameTotal() }.getOrDefault(0L) else 0L
}
