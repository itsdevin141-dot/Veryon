package com.movtery.zalithlauncher.feature.performance

import android.app.Activity
import android.content.Context
import android.opengl.EGL14
import android.opengl.GLES20
import android.os.Build
import android.util.Log
import com.movtery.zalithlauncher.feature.MCOptions
import org.json.JSONObject

/**
 * FPS boost menus for Mali (Panfrost / Mali blob) and FreeDreno (Adreno) phones.
 *
 * Every vendor has its own master switch ("Fps Boost") and its own sub options. A sub option is on
 * by default, so turning the master switch on enables the whole profile; each sub option can then be
 * switched off alone. A profile only applies when the phone's GPU matches it (or the GPU could not be
 * detected), so the Mali profile never touches an Adreno phone and the other way round.
 *
 * What a profile does:
 *  - environment variables for the renderer (no GL error checks, Mesa glthread, no vsync, bigger shader cache)
 *  - a lighter options.txt preset (fast graphics, fewer particles, lower distances, uncapped FPS).
 *    The original values are saved and put back when the profile is switched off.
 *  - sustained performance mode and the highest refresh rate of the screen
 */
object GpuBoost {
    private const val TAG = "VeryonGpuBoost"
    private const val PREFS = "veryon_gpu_boost"

    enum class Vendor(val key: String, val title: String) {
        MALI("mali", "Mali"),
        ADRENO("adreno", "FreeDreno (Adreno)"),
        OTHER("other", "Other"),
        UNKNOWN("unknown", "Unknown")
    }

    /** Sub options. All of them default to on, they only count while the master switch is on. */
    class Option(val key: String, val title: String, val summary: String)

    val GL_OPT = Option("gl_opt", "Cut GL call overhead",
        "No GL error checks after every call and faster math. Less CPU work per frame.")
    val GLTHREAD = Option("glthread", "Threaded GL (Mesa glthread)",
        "Moves GL work to a second thread. Helps most in big worlds. Mesa renderers only.")
    val UNCAP = Option("uncap", "Uncap FPS / VSync off",
        "Removes the game's FPS limit and turns its VSync off.")
    val LIGHT = Option("light", "Lighter graphics preset",
        "Fast graphics, fewer particles, no entity shadows, lower render and simulation distance. Your old values come back when you turn the boost off.")
    val SHADER_CACHE = Option("shader_cache", "Bigger shader cache",
        "Keeps compiled shaders on disk so there are fewer stutters. Mesa renderers only.")
    val ZINK_LAZY = Option("zink_lazy", "Zink lazy descriptors",
        "Cheaper descriptor handling for Vulkan drivers. Zink renderer only.")
    val BIG_CORES = Option("big_cores", "Pin game to big CPU cores",
        "Keeps the game threads on the fast cores of the phone.")
    val SCREEN = Option("screen", "Sustained performance + max refresh rate",
        "Less throttling when the phone gets warm, and the highest screen refresh rate.")

    val OPTIONS = listOf(GL_OPT, GLTHREAD, UNCAP, LIGHT, SHADER_CACHE, ZINK_LAZY, BIG_CORES, SCREEN)

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ---------------------------------------------------------------- detection

    /** Cached GPU vendor. A failed detection is not cached, so the next call tries again. */
    @JvmStatic
    fun detect(c: Context): Vendor {
        val p = prefs(c)
        p.getString("vendor", null)?.let { saved ->
            Vendor.values().firstOrNull { it.key == saved }?.let { return it }
        }
        val name = queryGlRenderer() ?: return Vendor.UNKNOWN
        val lower = name.lowercase()
        val vendor = when {
            lower.contains("mali") -> Vendor.MALI
            lower.contains("adreno") -> Vendor.ADRENO
            else -> Vendor.OTHER
        }
        p.edit().putString("vendor", vendor.key).putString("gpu_name", name).apply()
        return vendor
    }

    /** Name of the phone's GPU, for the label of the menus. */
    @JvmStatic
    fun gpuName(c: Context): String {
        detect(c)
        return prefs(c).getString("gpu_name", null) ?: "not detected"
    }

    private fun queryGlRenderer(): String? {
        var display = EGL14.EGL_NO_DISPLAY
        var context = EGL14.EGL_NO_CONTEXT
        var surface = EGL14.EGL_NO_SURFACE
        try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (display == EGL14.EGL_NO_DISPLAY) return null
            val version = IntArray(2)
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) return null
            val configAttrs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<android.opengl.EGLConfig>(1)
            val count = IntArray(1)
            if (!EGL14.eglChooseConfig(display, configAttrs, 0, configs, 0, 1, count, 0) || count[0] == 0) return null
            context = EGL14.eglCreateContext(display, configs[0],
                EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
            if (context == EGL14.EGL_NO_CONTEXT) return null
            surface = EGL14.eglCreatePbufferSurface(display, configs[0],
                intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
            if (!EGL14.eglMakeCurrent(display, surface, surface, context)) return null
            return GLES20.glGetString(GLES20.GL_RENDERER)
        } catch (e: Throwable) {
            Log.w(TAG, "GPU detection failed", e)
            return null
        } finally {
            runCatching {
                if (display != EGL14.EGL_NO_DISPLAY) {
                    EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                    if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
                    if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                    EGL14.eglTerminate(display)
                }
            }
        }
    }

    // ---------------------------------------------------------------- settings

    @JvmStatic
    fun isBoost(c: Context, v: Vendor) = prefs(c).getBoolean("${v.key}_boost", false)

    @JvmStatic
    fun setBoost(c: Context, v: Vendor, on: Boolean) {
        prefs(c).edit().putBoolean("${v.key}_boost", on).apply()
    }

    fun isOption(c: Context, v: Vendor, o: Option) = prefs(c).getBoolean("${v.key}_${o.key}", true)

    fun setOption(c: Context, v: Vendor, o: Option, on: Boolean) {
        prefs(c).edit().putBoolean("${v.key}_${o.key}", on).apply()
    }

    /** A profile is active when its master switch is on and the phone has that GPU (or the GPU is unknown). */
    private fun active(c: Context, v: Vendor): Boolean {
        if (!isBoost(c, v)) return false
        val gpu = detect(c)
        return gpu == v || gpu == Vendor.UNKNOWN
    }

    private fun on(c: Context, v: Vendor, o: Option) = active(c, v) && isOption(c, v, o)

    private fun anyOn(c: Context, o: Option) = on(c, Vendor.MALI, o) || on(c, Vendor.ADRENO, o)

    // ---------------------------------------------------------------- environment

    /** Called while the game's environment is built. Never replaces a value the renderer or the user set. */
    @JvmStatic
    fun applyEnv(c: Context, env: MutableMap<String, String>, rendererId: String) {
        val gl4es = rendererId.startsWith("opengles")
        val zink = rendererId.contains("zink")
        if (anyOn(c, GL_OPT)) {
            if (gl4es) {
                env.putIfAbsent("LIBGL_NOERROR", "1")
                env.putIfAbsent("LIBGL_FASTMATH", "1")
            } else {
                env.putIfAbsent("MESA_NO_ERROR", "1")
            }
        }
        if (!gl4es) {
            if (anyOn(c, GLTHREAD)) env.putIfAbsent("mesa_glthread", "true")
            if (anyOn(c, UNCAP)) env.putIfAbsent("vblank_mode", "0")
            if (anyOn(c, SHADER_CACHE)) {
                env.putIfAbsent("MESA_SHADER_CACHE_MAX_SIZE", "1G")
                env.putIfAbsent("MESA_GLSL_CACHE_MAX_SIZE", "1G")
                env.putIfAbsent("MESA_DISK_CACHE_SINGLE_FILE", "true")
            }
        }
        if (zink && anyOn(c, ZINK_LAZY)) env.putIfAbsent("ZINK_DESCRIPTORS", "lazy")
        if (anyOn(c, BIG_CORES)) env.putIfAbsent("POJAV_BIG_CORE_AFFINITY", "1")
        if (active(c, Vendor.MALI) || active(c, Vendor.ADRENO)) Log.i(TAG, "profile applied for ${detect(c).title}")
    }

    // ---------------------------------------------------------------- options.txt preset

    private const val BACKUP_KEY = "options_backup"

    /**
     * Called once when the game starts, before options.txt is written. First it puts back everything this
     * preset changed the last time (a value is only restored if the player did not change it since),
     * then it applies the preset if a profile is active.
     */
    @JvmStatic
    fun applyGameOptions(c: Context) {
        val p = prefs(c)
        runCatching {
            // 1. undo the previous preset
            p.getString(BACKUP_KEY, null)?.let { json ->
                val backup = JSONObject(json)
                for (key in backup.keys()) {
                    val entry = backup.getJSONArray(key)
                    val original = if (entry.isNull(0)) null else entry.getString(0)
                    val applied = entry.getString(1)
                    if (MCOptions.get(key) == applied) {
                        if (original == null) MCOptions.remove(key) else MCOptions.set(key, original)
                    }
                }
                p.edit().remove(BACKUP_KEY).apply()
            }

            // 2. build the new preset
            val wanted = LinkedHashMap<String, String>()
            if (anyOn(c, UNCAP)) {
                wanted["maxFps"] = "260"
                wanted["enableVsync"] = "false"
            }
            if (anyOn(c, LIGHT)) {
                wanted["graphicsMode"] = "0"          // 1.21.x: fast
                wanted["fancyGraphics"] = "false"     // older versions
                wanted["particles"] = "2"             // minimal
                wanted["entityShadows"] = "false"
                wanted["ao"] = "false"
                wanted["biomeBlendRadius"] = "0"
                wanted["mipmapLevels"] = "0"
                wanted["cloudStatus"] = "\"off\""
                wanted["renderClouds"] = "false"
                MCOptions.get("renderDistance")?.toIntOrNull()?.let { if (it > 8) wanted["renderDistance"] = "8" }
                MCOptions.get("simulationDistance")?.toIntOrNull()?.let { if (it > 6) wanted["simulationDistance"] = "6" }
                MCOptions.get("entityDistanceScaling")?.toFloatOrNull()?.let { if (it > 0.6f) wanted["entityDistanceScaling"] = "0.6" }
            }
            if (wanted.isEmpty()) return

            // 3. remember the originals, then apply. Keys the game version does not know are ignored by Minecraft.
            val backup = JSONObject()
            for ((key, value) in wanted) {
                val original = MCOptions.get(key)
                if (original == value) continue
                backup.put(key, org.json.JSONArray().put(original ?: JSONObject.NULL).put(value))
                MCOptions.set(key, value)
            }
            p.edit().putString(BACKUP_KEY, backup.toString()).apply()
        }.onFailure { Log.w(TAG, "options preset failed", it) }
    }

    // ---------------------------------------------------------------- live effects

    /** Sustained performance mode and the highest refresh rate. Works while the game is running. */
    @JvmStatic
    fun applyLive(a: Activity) {
        a.runOnUiThread {
            if (Build.VERSION.SDK_INT >= 24) runCatching { a.window.setSustainedPerformanceMode(true) }
            runCatching {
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
    }

    /** Called when the game starts: applies the screen part of an active profile. */
    @JvmStatic
    fun applyOnGameStart(a: Activity) {
        if (anyOn(a, SCREEN)) applyLive(a)
    }
}
