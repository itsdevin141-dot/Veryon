package com.movtery.zalithlauncher.feature.studio

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.Color
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import com.movtery.zalithlauncher.ui.theme.ThemeManager
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.widget.EditText
import android.widget.Toast
import net.kdt.pojavlaunch.MinecraftGLSurface
import net.kdt.pojavlaunch.customcontrols.mouse.Touchpad
import org.lwjgl.glfw.CallbackBridge
import java.io.File

object VeryonStudio {
    private val main = Handler(Looper.getMainLooper())
    private var session: Session? = null

    private fun prefs(c: Context) = c.getSharedPreferences("veryon_studio", Context.MODE_PRIVATE)
    private fun toast(c: Context, s: String) = main.post { Toast.makeText(c.applicationContext, s, Toast.LENGTH_SHORT).show() }

    @JvmStatic
    fun gameResolution(c: Context): IntArray? {
        val w = prefs(c).getInt("gw", 0)
        val h = prefs(c).getInt("gh", 0)
        return if (w > 0 && h > 0) intArrayOf(w, h) else null
    }

    @JvmStatic
    fun isLowEnd(c: Context) = gameResolution(c)?.let { it[0] == 1280 && it[1] == 720 } == true

    /** Forces 1280x720; switching it off brings back the resolution used before. */
    @JvmStatic
    fun setLowEnd(game: MinecraftGLSurface, on: Boolean) {
        val p = prefs(game.context)
        if (on == isLowEnd(game.context)) return
        val e = p.edit()
        if (on) e.putInt("prev_gw", p.getInt("gw", 0)).putInt("prev_gh", p.getInt("gh", 0))
            .putInt("gw", 1280).putInt("gh", 720)
        else e.putInt("gw", p.getInt("prev_gw", 0)).putInt("gh", p.getInt("prev_gh", 0))
        e.apply()
        game.refreshSize()
    }

    /** Called whenever a recording starts or stops, so open menus can refresh their Start/Stop label. */
    @JvmField
    var stateListener: (() -> Unit)? = null

    @JvmStatic
    fun isRecording() = session != null

    @JvmStatic
    fun toggleRecording(a: Activity, game: MinecraftGLSurface, pad: Touchpad) {
        if (session == null) requestStart(a, game, pad) else stop()
    }

    /** Studio keeps the extras. The recording settings live in the Game Menu and the launcher settings. */
    @JvmStatic
    fun showMenu(a: Activity, game: MinecraftGLSurface, pad: Touchpad) {
        val p = prefs(a)
        fun onOff(v: Boolean) = if (v) "On" else "Off"
        fun entry(title: String, action: () -> Unit) = Pair(title, action)
        val entries = listOf(
            entry(if (session == null) "Start recording" else "Stop recording") { toggleRecording(a, game, pad) },
            entry("Screenshot") { main.postDelayed({ screenshot(a, game, pad) }, 200) },
            entry("Song player") { SongPlayer.show(a) },
            entry("Sustained performance: " + onOff(p.getBoolean("boost_sustained", true))) {
                p.edit().putBoolean("boost_sustained", !p.getBoolean("boost_sustained", true)).apply()
                toast(a, "Applies next time the game starts")
            },
            entry("Max refresh rate: " + onOff(p.getBoolean("boost_refresh", true))) {
                p.edit().putBoolean("boost_refresh", !p.getBoolean("boost_refresh", true)).apply()
                toast(a, "Applies next time the game starts")
            }
        )
        VeryonGlass.show(a, "Veryon Studio 1.0", entries.map { it.first }) { i -> entries[i].second() }
    }

    // ---- Record button: one pill at the top centre of the game, hidden with its own small button ----

    @JvmStatic
    fun installRecordButton(a: Activity, game: MinecraftGLSurface, pad: Touchpad) {
        if (prefs(a).getBoolean("record_button", true)) showRecordPill(a, game, pad)
    }

    @JvmStatic
    fun setRecordButtonVisible(a: Activity, game: MinecraftGLSurface, pad: Touchpad, visible: Boolean) {
        if (visible) showRecordPill(a, game, pad) else removeRecordPill(a)
    }

    private const val PILL_TAG = "veryon_record_pill"

    private fun removeRecordPill(a: Activity) {
        val v = a.window.decorView.findViewWithTag<View>(PILL_TAG) ?: return
        (v.parent as? ViewGroup)?.removeView(v)
    }

    private fun showRecordPill(a: Activity, game: MinecraftGLSurface, pad: Touchpad) {
        removeRecordPill(a)
        val d = a.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val pill = LinearLayout(a).apply {
            tag = PILL_TAG
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            elevation = 10 * d
            background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(0xB3141A24.toInt())
                setStroke(dp(1), 0x40FFFFFF)
            }
            setPadding(dp(4), dp(2), dp(4), dp(2))
        }
        val label = TextView(a).apply {
            textSize = 13f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(dp(12), dp(5), dp(10), dp(5))
            setOnClickListener { toggleRecording(a, game, pad) }
        }
        val mic = TextView(a).apply {
            textSize = 12f
            setTextColor(Color.WHITE)
            setPadding(dp(8), dp(5), dp(8), dp(5))
            visibility = View.GONE
            setOnClickListener { session?.rec?.let { it.micMuted = !it.micMuted } }
        }
        val hide = TextView(a).apply {
            text = "×"
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(0xCCFFFFFF.toInt())
            contentDescription = "Hide record button"
            setPadding(dp(8), 0, dp(8), dp(1))
            setOnClickListener {
                prefs(a).edit().putBoolean("record_button", false).apply()
                removeRecordPill(a)
                toast(a, if (session != null)
                    "Record button hidden, recording continues. Turn it on in Game Menu > Screen recording to stop."
                else "Record button hidden. Turn it on again in Game Menu > Screen recording.")
            }
        }
        pill.addView(label)
        pill.addView(mic)
        pill.addView(hide)
        var began = 0L
        val tick = object : Runnable {
            override fun run() {
                if (pill.parent == null) return
                val s = session
                if (s == null) {
                    began = 0L
                    label.text = "● Record"
                    label.setTextColor(Color.WHITE)
                    mic.visibility = View.GONE
                } else {
                    if (began == 0L) began = SystemClock.elapsedRealtime()
                    val sec = (SystemClock.elapsedRealtime() - began) / 1000
                    label.text = "■ %02d:%02d".format(sec / 60, sec % 60)
                    label.setTextColor(0xFFFF6B6B.toInt())
                    if (prefs(a).getBoolean("mic", false)) {
                        mic.visibility = View.VISIBLE
                        mic.text = if (s.rec.micMuted) "Mic off" else "Mic on"
                    } else mic.visibility = View.GONE
                }
                main.postDelayed(this, 400)
            }
        }
        a.addContentView(pill, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
            .apply { topMargin = dp(4) })
        tick.run()
    }

    private fun pick(a: Activity, title: String, values: List<Int>, done: (Int) -> Unit) {
        VeryonGlass.show(a, title, values.map { it.toString() }) { i -> done(values[i]) }
    }

    @JvmStatic
    fun applyGameResolution(game: MinecraftGLSurface, width: Int, height: Int): Boolean {
        if ((width == 0 && height == 0)) {
            prefs(game.context).edit().remove("gw").remove("gh").apply()
            game.refreshSize()
            return true
        }
        if (width !in 320..7680 || height !in 240..4320) return false
        val ratio = width.toFloat() / height
        if (ratio !in 0.5f..3.5f) return false
        prefs(game.context).edit().putInt("gw", width / 2 * 2).putInt("gh", height / 2 * 2).apply()
        game.refreshSize()
        return true
    }

    @JvmStatic
    fun showResolutionPicker(a: Activity, game: MinecraftGLSurface) {
        pickGameResolution(a, game)
    }

    private fun pickGameResolution(a: Activity, game: MinecraftGLSurface) {
        val options = arrayOf("Auto", "1080x1080", "1440x1080", "1920x1080", "2560x1440", "Custom…")
        fun save(w: Int, h: Int) {
            prefs(a).edit().putInt("gw", w).putInt("gh", h).apply()
            game.refreshSize()
        }
        AlertDialog.Builder(a).setTitle("Game resolution").setItems(options) { _, i ->
            when (i) {
                0 -> save(0, 0)
                options.lastIndex -> {
                    val input = EditText(a).apply { hint = "1600x900" }
                    AlertDialog.Builder(a).setView(input).setPositiveButton("OK") { _, _ ->
                        val v = input.text.toString().lowercase().split("x").mapNotNull { it.trim().toIntOrNull() }
                        if (v.size == 2 && v.all { it in 320..3840 }) save(v[0] / 2 * 2, v[1] / 2 * 2)
                        else toast(a, "Use this format: 1600x900")
                    }.show()
                }
                else -> options[i].split("x").let { save(it[0].toInt(), it[1].toInt()) }
            }
        }.show()
    }

    /** Output size: the short side is [short], the aspect follows the game's own resolution. */
    private fun outputSize(short: Int): Pair<Int, Int> {
        val w = CallbackBridge.windowWidth.coerceAtLeast(2)
        val h = CallbackBridge.windowHeight.coerceAtLeast(2)
        val k = short.toFloat() / minOf(w, h)
        return Pair((w * k).toInt() / 2 * 2, (h * k).toInt() / 2 * 2)
    }

    /** Copies only the game picture into [bmp]; launcher controls are separate views, so they never appear. */
    private fun grab(game: MinecraftGLSurface, bmp: Bitmap, handler: Handler, done: (Boolean) -> Unit) {
        when (val v = game.gameView) {
            is SurfaceView ->
                if (v.holder.surface.isValid) PixelCopy.request(v, null as Rect?, bmp, { done(it == PixelCopy.SUCCESS) }, handler)
                else handler.post { done(false) }
            is TextureView -> main.post {
                val ok = v.isAvailable
                if (ok) v.getBitmap(bmp)
                handler.post { done(ok) }
            }
            else -> handler.post { done(false) }
        }
    }

    private fun drawCursor(bmp: Bitmap, game: MinecraftGLSurface, pad: Touchpad) {
        val v = game.gameView ?: return
        pad.drawCursor(android.graphics.Canvas(bmp), bmp.width.toFloat() / v.width, bmp.height.toFloat() / v.height)
    }

    /**
     * Screenshot of the whole game screen: the picture covers the full area the game is shown in (the
     * parent of the game view), so nothing is cut off. When the game runs in a fixed window with black
     * bars around it, the bars are part of the picture, just like on the screen.
     */
    private fun screenshot(a: Activity, game: MinecraftGLSurface, pad: Touchpad) {
        val view = game.gameView
        if (view == null || view.width <= 0 || view.height <= 0) { toast(a, "Screenshot failed"); return }
        val area = (view.parent as? View)?.takeIf { it.width > 0 && it.height > 0 }
        val areaW = area?.width ?: view.width
        val areaH = area?.height ?: view.height
        // game picture at the game's own resolution
        val gw = CallbackBridge.windowWidth.coerceAtLeast(2)
        val gh = CallbackBridge.windowHeight.coerceAtLeast(2)
        val shot = Bitmap.createBitmap(gw, gh, Bitmap.Config.ARGB_8888)
        grab(game, shot, main) { ok ->
            if (!ok) { toast(a, "Screenshot failed"); return@grab }
            if (prefs(a).getBoolean("cursor", true)) drawCursor(shot, game, pad)
            Thread {
                try {
                    // output keeps the aspect of the whole game area; the short side is as sharp as the game
                    val k = minOf(gw, gh).toFloat() / minOf(areaW, areaH)
                    val outW = (areaW * k).toInt().coerceAtLeast(2) / 2 * 2
                    val outH = (areaH * k).toInt().coerceAtLeast(2) / 2 * 2
                    val sx = outW.toFloat() / areaW
                    val sy = outH.toFloat() / areaH
                    val dst = RectF(view.left * sx, view.top * sy, view.right * sx, view.bottom * sy)
                    val full = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                    val canvas = android.graphics.Canvas(full)
                    canvas.drawColor(Color.BLACK)
                    canvas.drawBitmap(shot, null, dst, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
                    val file = File(a.cacheDir, "shot.png")
                    file.outputStream().use { full.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    publish(a.applicationContext, file, "Veryon_${System.currentTimeMillis()}.png", false)
                } catch (e: Exception) {
                    toast(a, "Screenshot failed: ${e.message}")
                }
            }.start()
        }
    }

    private fun publish(c: Context, file: File, name: String, video: Boolean) {
        try {
            val dir = if (video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(MediaStore.MediaColumns.MIME_TYPE, if (video) "video/mp4" else "image/png")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "$dir/Veryon")
                }
                val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                val uri = c.contentResolver.insert(base, values)!!
                c.contentResolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
                toast(c, "Saved to $dir/Veryon")
            } else {
                val target = File(c.getExternalFilesDir(dir), name)
                file.copyTo(target, true)
                toast(c, "Saved to ${target.absolutePath}")
            }
            file.delete()
        } catch (e: Exception) {
            toast(c, "Save failed: ${e.message}")
        }
    }

    private fun requestStart(a: Activity, game: MinecraftGLSurface, pad: Touchpad) {
        val p = prefs(a)
        // The video comes straight from the game surface, so recording starts at once with no prompt.
        // The system screen-capture dialog only appears if the player turned on "Record game sound".
        val sound = p.getBoolean("game_sound", false)
        val mic = p.getBoolean("mic", false)
        if (!sound && !mic) {
            start(a, game, pad, null, false)
            return
        }
        RecordPermissionActivity.callback = permission@{ granted, code, data ->
            if (!granted) {
                toast(a, "Allow the permission so the game sound can be recorded")
                return@permission
            }
            if (!sound || data == null) {
                main.postDelayed({ start(a, game, pad, null, mic) }, 500)
                return@permission
            }
            val app = a.applicationContext
            RecordService.onReady = {
                main.postDelayed({
                    try {
                        val manager = app.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                        start(a, game, pad, manager.getMediaProjection(code, data), mic)
                    } catch (e: Exception) {
                        app.stopService(Intent(app, RecordService::class.java))
                        toast(app, "Cannot record game sound: ${e.message}")
                    }
                }, 500)
            }
            app.startForegroundService(Intent(app, RecordService::class.java))
        }
        a.startActivity(Intent(a, RecordPermissionActivity::class.java)
            .putExtra(RecordPermissionActivity.EXTRA_PROJECTION, sound))
    }

    private fun start(a: Activity, game: MinecraftGLSurface, pad: Touchpad, projection: MediaProjection?, mic: Boolean) {
        val app = a.applicationContext
        fun cleanup() {
            projection?.stop()
            app.stopService(Intent(app, RecordService::class.java))
        }
        if (session != null || a.isFinishing) return cleanup()
        val p = prefs(a)
        val short = p.getInt("res", 1080)
        val (w, h) = outputSize(short)
        val (outW, outH) = when (p.getInt("shape", 0)) {
            1 -> Pair(short * 16 / 9 / 2 * 2, short)
            2 -> Pair(short * 4 / 3 / 2 * 2, short)
            3 -> Pair(short, short)
            else -> Pair(w, h)
        }
        val fps = p.getInt("fps", 60)
        val file = File(a.cacheDir, "record.mp4")
        val rec = try {
            AvRecorder(file, outW, outH, fps, p.getInt("mbps", 16) * 1_000_000,
                projection, mic, p.getBoolean("noise", false))
        } catch (e: Exception) {
            android.util.Log.w("VeryonStudio", e)
            cleanup()
            toast(a, "Recording failed, try lower quality or FPS")
            return
        }
        session = Session(app, rec, file, game, pad, w, h, outW, outH, fps, p.getBoolean("cursor", true)) {
            cleanup()
            main.post { stateListener?.invoke() }
        }.also { it.next() }
        stateListener?.invoke()
        toast(a, "Recording started")
    }

    @JvmStatic
    fun stop() {
        session?.finish()
        session = null
        stateListener?.invoke()
    }

    private class Session(
        val context: Context, val rec: AvRecorder, val file: File,
        val game: MinecraftGLSurface, val pad: Touchpad,
        w: Int, h: Int, outW: Int, outH: Int, fps: Int, val cursor: Boolean,
        val onEnd: () -> Unit
    ) {
        private val dst = minOf(outW.toFloat() / w, outH.toFloat() / h).let { k ->
            val dw = w * k
            val dh = h * k
            RectF((outW - dw) / 2, (outH - dh) / 2, (outW + dw) / 2, (outH + dh) / 2)
        }
        private val thread = HandlerThread("veryon-rec").apply { start() }
        private val handler = Handler(thread.looper)
        private val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        private val interval = 1000L / fps
        @Volatile private var running = true

        fun next() {
            val began = SystemClock.uptimeMillis()
            grab(game, bmp, handler) { ok ->
                if (!running) return@grab
                if (ok) try {
                    if (cursor) drawCursor(bmp, game, pad)
                    val surface = rec.surface
                    val canvas = surface.lockHardwareCanvas()
                    canvas.drawColor(Color.BLACK)
                    canvas.drawBitmap(bmp, null, dst, null)
                    surface.unlockCanvasAndPost(canvas)
                } catch (e: Exception) {
                    android.util.Log.w("VeryonStudio", e)
                }
                handler.postDelayed({ if (running) next() }, (interval - (SystemClock.uptimeMillis() - began)).coerceAtLeast(0))
            }
        }

        fun finish() {
            running = false
            handler.post {
                val ok = rec.stop()
                onEnd()
                if (ok) publish(context, file, "Veryon_${System.currentTimeMillis()}.mp4", true)
                else toast(context, "Recording too short or failed")
                thread.quitSafely()
            }
        }
    }
}
