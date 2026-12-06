package com.movtery.zalithlauncher.feature.performance

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock

/**
 * Reads the device's thermal state and condenses it into four levels:
 *
 * 0 = cool, 1 = warming up, 2 = hot, 3 = about to be throttled by the system.
 *
 * Sources, best first:
 *  - Android 11+  : thermal headroom forecast (10 s ahead)  -> lets us react *before* throttling
 *  - Android 10+  : thermal status
 *  - older/no data: battery temperature
 *
 * The level rises immediately but only falls after it has stayed lower for a while,
 * so the resolution does not bounce up and down around a threshold.
 */
class ThermalMonitor(private val context: Context) {
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager

    var level = 0
        private set

    private var lowerSinceMs = 0L

    /** Samples the sensors; call about once per second. Returns the (debounced) level. */
    fun poll(): Int {
        val raw = readRawLevel()
        val now = SystemClock.elapsedRealtime()

        if (raw >= level) {
            level = raw
            lowerSinceMs = 0L
        } else {
            if (lowerSinceMs == 0L) lowerSinceMs = now
            if (now - lowerSinceMs >= COOL_DOWN_MS) {
                level -= 1
                lowerSinceMs = 0L
            }
        }
        return level
    }

    private fun readRawLevel(): Int {
        var result = 0
        var haveData = false

        val pm = powerManager
        if (pm != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val headroom = runCatching { pm.getThermalHeadroom(HEADROOM_FORECAST_S) }.getOrDefault(Float.NaN)
                if (!headroom.isNaN()) {
                    haveData = true
                    result = maxOf(
                        result, when {
                            headroom >= 1.0f -> 3
                            headroom >= 0.85f -> 2
                            headroom >= 0.70f -> 1
                            else -> 0
                        }
                    )
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                haveData = true
                result = maxOf(
                    result, when (pm.currentThermalStatus) {
                        PowerManager.THERMAL_STATUS_NONE, PowerManager.THERMAL_STATUS_LIGHT -> 0
                        PowerManager.THERMAL_STATUS_MODERATE -> 2
                        else -> 3 // SEVERE, CRITICAL, EMERGENCY, SHUTDOWN
                    }
                )
            }
        }

        if (!haveData) result = maxOf(result, levelFromBatteryTemperature())
        return result
    }

    private fun levelFromBatteryTemperature(): Int {
        val intent: Intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return 0
        val tenthsC = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        if (tenthsC == Int.MIN_VALUE) return 0
        val celsius = tenthsC / 10f
        return when {
            celsius >= 44f -> 3
            celsius >= 41.5f -> 2
            celsius >= 39f -> 1
            else -> 0
        }
    }

    private companion object {
        const val HEADROOM_FORECAST_S = 10
        const val COOL_DOWN_MS = 15_000L
    }
}
