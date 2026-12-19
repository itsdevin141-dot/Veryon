package com.movtery.zalithlauncher.feature.performance

import android.app.ActivityManager
import android.content.Context
import android.util.Log
import com.movtery.zalithlauncher.setting.AllSettings

/**
 * Memory pre-warming.
 *
 * The launcher already launches the JVM with -Xms == -Xmx, so the heap is *reserved* up front,
 * but the pages are only touched lazily: during the first minutes of play every new page costs
 * a page fault, and the first GC cycles walk memory the kernel still has to hand out.
 * `-XX:+AlwaysPreTouch` makes the JVM touch the whole heap while it starts, so those faults
 * happen on the loading screen instead of during gameplay.
 *
 * Safety: touching memory makes it resident. If the heap would take most of the RAM that is
 * currently free, Android's low-memory killer is likelier to kill the game, so in that case
 * pre-warming is skipped.
 */
object MemoryPrewarm {
    private const val TAG = "VeryonMemoryPrewarm"
    private const val MAX_FRACTION_OF_FREE_RAM = 0.6

    @JvmStatic
    fun extraJvmArgs(context: Context, heapMb: Int): List<String> {
        if (!AllSettings.memoryPrewarm.getValue()) return emptyList()

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val info = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(info)
        val availMb = info.availMem / (1024 * 1024)

        if (availMb > 0 && heapMb > availMb * MAX_FRACTION_OF_FREE_RAM) {
            Log.w(TAG, "Skipped: heap ${heapMb}MB is more than 60% of the free RAM (${availMb}MB)")
            return emptyList()
        }
        Log.i(TAG, "Pre-touching ${heapMb}MB of heap (free RAM: ${availMb}MB)")
        return listOf("-XX:+AlwaysPreTouch")
    }
}
