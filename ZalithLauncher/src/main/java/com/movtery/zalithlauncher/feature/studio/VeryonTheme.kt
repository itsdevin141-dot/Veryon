package com.movtery.zalithlauncher.feature.studio

import android.app.Activity
import android.app.Application
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.VideoView
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.feature.background.BackgroundManager
import com.movtery.zalithlauncher.feature.background.BackgroundType
import com.movtery.zalithlauncher.setting.AllSettings
import kotlin.math.sin
import kotlin.random.Random

object VeryonTheme {
    private enum class Scene { NONE, OCEAN, CHRISTMAS, GLACIER, SAKURA, AURORA, SUNSET, SATURN }

    /** direction: 1 falls, -1 rises. sky is top to bottom; panel recolors the cards. */
    private class Theme(
        val name: String, val tint: Int, val colors: IntArray, val direction: Int, val speed: Float,
        val scene: Scene = Scene.NONE, val sky: IntArray = intArrayOf(), val panel: Int = 0, val rain: Boolean = false
    )

    private fun c(v: Long) = v.toInt()

    private val themes = listOf(
        Theme("None", 0, intArrayOf(), 1, 0f),
        Theme("Christmas", 0, intArrayOf(Color.WHITE), 1, 50f, Scene.CHRISTMAS,
            intArrayOf(c(0xFF0F2A1C), c(0xFF23442C), c(0xFF6B2A22)), c(0xAA14301F)),
        Theme("Ocean", 0x22006C9E, intArrayOf(c(0x99BDEFFF), c(0x6680DFFF)), -1, 24f,
            Scene.OCEAN, intArrayOf(c(0xFF031827), c(0xFF075985), c(0xFF0E7490)), c(0xAA062B46)),
        Theme("Sakura", 0, intArrayOf(c(0xFFFFB7D0), c(0xFFFF8FB8), c(0xFFFFC9DD), c(0xFFF77FAE)), 1, 45f, Scene.SAKURA,
            intArrayOf(c(0xFF6E3A5C), c(0xFFC76F97), c(0xFFF2C4D4)), c(0x99401E36)),
        Theme("Glacier", 0, intArrayOf(Color.WHITE, c(0xFFCDEBFF)), 1, 40f, Scene.GLACIER,
            intArrayOf(c(0xFF0B2233), c(0xFF1F5570), c(0xFF5F93AA)), c(0x99102C40)),
        Theme("Northern Lights", 0, intArrayOf(c(0xAAFFFFFF)), 1, 8f, Scene.AURORA,
            intArrayOf(c(0xFF03121C), c(0xFF0A2E36), c(0xFF123C42)), c(0x990A2229)),
        Theme("Sunset", 0, intArrayOf(), 1, 0f, Scene.SUNSET,
            intArrayOf(c(0xFF7A3B12), c(0xFFD18A1F), c(0xFFB23A2A), c(0xFF35122E)), c(0x99421C10)),
        Theme("Saturn", 0, intArrayOf(c(0xFFE9DDFF)), 1, 320f, Scene.SATURN,
            intArrayOf(c(0xFF08040F), c(0xFF1C0F33), c(0xFF2E1650)), c(0x991B0F30))
    )

    private fun prefs(c: Context) = c.getSharedPreferences("veryon_studio", Context.MODE_PRIVATE)
    private fun current(c: Context) = themes.firstOrNull { it.name == prefs(c).getString("theme_name", "Ocean") } ?: themes.first { it.name == "Ocean" }

    fun showPicker(a: Activity) {
        VeryonGlass.show(a, "Theme", themes.map { it.name }, themes.indexOf(current(a))) { i ->
            prefs(a).edit().putString("theme_name", themes[i].name).commit()
            // the game screen is never themed, so only launcher screens are rebuilt
            if (!isGame(a)) a.recreate()
        }
    }

    @JvmStatic
    fun install(app: Application) {
        val launcherPrefs = app.getSharedPreferences("veryon_launcher", Context.MODE_PRIVATE)
        if (!launcherPrefs.getBoolean("ocean_default_migrated", false)) {
            AllSettings.launcherTheme.put("ocean").save()
            launcherPrefs.edit().putBoolean("ocean_default_migrated", true).apply()
        }
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(a: Activity) = apply(a)
            override fun onActivityPaused(a: Activity) { if (isGame(a)) VeryonStudio.stop() }
            override fun onActivityCreated(a: Activity, s: Bundle?) {
                if (!isGame(a) && a !is RecordPermissionActivity && AllSettings.minecraftFont.getValue())
                    a.theme.applyStyle(R.style.VeryonMinecraftFont, true)
            }
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, s: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
    }

    private fun isGame(a: Activity) = a.javaClass.name == "net.kdt.pojavlaunch.MainActivity"

    private fun effectsFor(c: Context, t: Theme): Theme {
        val p = c.getSharedPreferences("veryon_launcher", Context.MODE_PRIVATE)
        val mode = if (p.getBoolean("disable_effects", false)) "none" else p.getString("effects", "theme")
        return when (mode) {
            "none" -> Theme("None", t.tint, intArrayOf(), 1, 0f)
            "snow" -> Theme("Snow", t.tint, intArrayOf(Color.WHITE), 1, 40f)
            "rain" -> Theme("Rain", t.tint, intArrayOf(0x99BFE3FF.toInt()), 1, 500f, rain = true)
            "sakura" -> Theme("Sakura", t.tint, intArrayOf(0xFFFFB7D0.toInt(), 0xFFFF8FB8.toInt(), 0xFFFFC9DD.toInt(), 0xFFF77FAE.toInt()), 1, 45f, Scene.SAKURA)
            else -> t
        }
    }

    /** Effects are for the launcher screens only, never on top of the game. */
    private fun apply(a: Activity) {
        if (isGame(a) || a is RecordPermissionActivity) return
        if (a.javaClass.name == "net.kdt.pojavlaunch.LauncherActivity") ActivationGate.check(a)
        val root = a.findViewById<ViewGroup>(android.R.id.content) ?: return
        root.findViewWithTag<View>("veryon_fx")?.let { root.removeView(it) }
        val theme = current(a)
        root.addView(Effects(a, effectsFor(a, theme)).apply { tag = "veryon_fx" })
        if (a.javaClass.name == "net.kdt.pojavlaunch.LauncherActivity") decorate(a, theme)
        if (a.javaClass.name == "net.kdt.pojavlaunch.LauncherActivity") {
            SongPlayer.folder()
        }
    }

    /** Puts the scenery behind the launcher UI and recolors its cards. */
    private fun decorate(a: Activity, theme: Theme) {
        val image = a.findViewById<View>(R.id.background_view) ?: return
        val parent = image.parent as? ViewGroup ?: return
        // a video or picture chosen by the person always wins over the theme scenery
        val videoUri = a.getSharedPreferences("veryon_launcher", Context.MODE_PRIVATE).getString("video_background_uri", null)
        if (!videoUri.isNullOrBlank()) {
            parent.findViewWithTag<View>("veryon_scene")?.let(parent::removeView)
            if (parent.findViewWithTag<View>("veryon_video_bg") == null) runCatching {
                val video = VideoView(a).apply {
                    tag = "veryon_video_bg"
                    setVideoURI(android.net.Uri.parse(videoUri))
                    setOnPreparedListener { player -> player.isLooping = true; player.setVolume(0f, 0f); start() }
                }
                parent.addView(video, parent.indexOfChild(image) + 1,
                    FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
            }
            return
        }
        parent.findViewWithTag<View>("veryon_video_bg")?.let(parent::removeView)
        if (BackgroundManager.hasBackgroundImage(BackgroundType.MAIN_MENU)) {
            parent.findViewWithTag<View>("veryon_scene")?.let(parent::removeView)
            return
        }
        if (theme.scene == Scene.NONE) return
        if (parent.findViewWithTag<View>("veryon_scene") != null) return
        parent.addView(Scenery(a, theme).apply { tag = "veryon_scene" },
            parent.indexOfChild(image) + 1, ViewGroup.LayoutParams(-1, -1))
        // pages are swapped later, so recolor on every layout
        parent.viewTreeObserver.addOnGlobalLayoutListener { recolor(parent, theme.panel) }
    }

    private fun recolor(v: View, color: Int) {
        val bg = v.background
        if (bg is GradientDrawable && v.getTag(R.id.background_view) != color) {
            (bg.mutate() as GradientDrawable).setColor(color)
            v.setTag(R.id.background_view, color)
        }
        if (v is ViewGroup) for (i in 0 until v.childCount) recolor(v.getChildAt(i), color)
    }

    private class Scenery(context: Context, private val theme: Theme) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            paint.shader = LinearGradient(0f, 0f, 0f, h, theme.sky, null, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
            when (theme.scene) {
                Scene.OCEAN -> {
                    for (band in 0..3) {
                        val base = 0.58f + band * 0.105f
                        val path = Path().apply {
                            moveTo(0f, h * base)
                            for (i in 0..80) {
                                val x = w * i / 80f
                                val y = h * (base + sin(i / 8f + band * 1.35f) * (0.025f + band * 0.004f))
                                lineTo(x, y)
                            }
                            lineTo(w, h)
                            lineTo(0f, h)
                            close()
                        }
                        paint.color = intArrayOf(c(0x6638BDF8), c(0x5538BDF8), c(0x4430A5C8), c(0x3338BDF8))[band]
                        canvas.drawPath(path, paint)
                    }
                    paint.color = c(0x66BAE6FD)
                    for (i in 0..24) {
                        val x = w * i / 24f
                        val y = h * (0.68f + sin(i * 0.8f) * 0.035f)
                        canvas.drawLine(x, y, x + w * 0.025f, y - h * 0.008f, paint)
                    }
                }
                Scene.CHRISTMAS -> {
                    hills(canvas, c(0xFF1C3A28), 0.82f, 0.08f)
                    hills(canvas, c(0xFFDCE8E4), 0.93f, 0.04f)
                }
                Scene.GLACIER -> {
                    peaks(canvas, c(0xFF7FB4CC), 0.45f)
                    peaks(canvas, c(0xFFC9E6F2), 0.68f)
                }
                Scene.SAKURA -> {
                    // a single snow-capped mountain
                    paint.color = c(0xFF7D4E78)
                    triangle(canvas, w * 0.55f, h * 0.35f, w * 0.45f, h)
                    paint.color = c(0xFFFCEAF2)
                    triangle(canvas, w * 0.55f, h * 0.35f, w * 0.09f, h * 0.48f)
                    hills(canvas, c(0xFFB8618C), 0.88f, 0.05f)
                    sakuraTree(canvas, w * 0.17f, h * 0.96f, h * 0.34f, 1f)
                    sakuraTree(canvas, w * 0.9f, h * 0.97f, h * 0.2f, -1f)
                }
                Scene.AURORA -> {
                    for (band in 0..2) for (i in 0..60) {
                        val x = w * i / 60f
                        val y = h * (0.12f + band * 0.09f) + sin(i / 7f + band * 2) * h * 0.06f
                        paint.shader = LinearGradient(0f, y, 0f, y + h * 0.3f,
                            c(0x6646FFB0), 0, Shader.TileMode.CLAMP)
                        canvas.drawRect(x, y, x + w / 60f, y + h * 0.3f, paint)
                    }
                    paint.shader = null
                    peaks(canvas, c(0xFF07181F), 0.7f)
                }
                Scene.SUNSET -> {
                    paint.color = c(0xFFFFD27A)
                    canvas.drawCircle(w * 0.55f, h * 0.68f, h * 0.14f, paint)
                    hills(canvas, c(0xFF4A1728), 0.74f, 0.04f)
                    hills(canvas, c(0xFF240B1E), 0.86f, 0.06f)
                }
                Scene.SATURN -> {
                    val x = w * 0.45f
                    val y = h * 0.45f
                    val r = h * 0.2f
                    paint.color = c(0xFF5B3F86)
                    canvas.drawCircle(x, y, r, paint)
                    canvas.save()
                    canvas.rotate(14f, x, y)
                    paint.style = Paint.Style.STROKE
                    paint.color = c(0x66C9B3F0)
                    for (k in 0..3) {
                        paint.strokeWidth = r * 0.07f
                        val rx = r * (1.45f + k * 0.17f)
                        canvas.drawOval(x - rx, y - rx * 0.28f, x + rx, y + rx * 0.28f, paint)
                    }
                    paint.style = Paint.Style.FILL
                    canvas.restore()
                }
                Scene.NONE -> {}
            }
        }

        /** A cherry tree: a bent trunk, forked branches and clouds of pink blossom. [lean] is 1 or -1. */
        private fun sakuraTree(canvas: Canvas, x: Float, ground: Float, size: Float, lean: Float) {
            val rnd = Random(if (lean > 0) 11 else 29)
            val blossoms = ArrayList<FloatArray>()
            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.ROUND
            fun branch(x0: Float, y0: Float, angle: Float, len: Float, thick: Float, depth: Int) {
                val x1 = x0 + kotlin.math.sin(angle.toDouble()).toFloat() * len
                val y1 = y0 - kotlin.math.cos(angle.toDouble()).toFloat() * len
                paint.color = c(0xFF3B1F2B)
                paint.strokeWidth = thick
                canvas.drawLine(x0, y0, x1, y1, paint)
                if (depth == 0) {
                    blossoms.add(floatArrayOf(x1, y1, size * (0.2f + rnd.nextFloat() * 0.07f)))
                    return
                }
                if (depth <= 2) blossoms.add(floatArrayOf(x1, y1, size * 0.13f))
                val spread = 0.45f + rnd.nextFloat() * 0.3f
                branch(x1, y1, angle - spread, len * (0.72f + rnd.nextFloat() * 0.1f), thick * 0.7f, depth - 1)
                branch(x1, y1, angle + spread * 0.9f, len * (0.7f + rnd.nextFloat() * 0.1f), thick * 0.7f, depth - 1)
                if (depth >= 3) branch(x1, y1, angle + (rnd.nextFloat() - 0.5f) * 0.3f, len * 0.6f, thick * 0.6f, depth - 2)
            }
            branch(x, ground, 0.12f * lean, size * 0.55f, size * 0.09f, 4)
            paint.style = Paint.Style.FILL
            val tones = intArrayOf(c(0xE6FFC2D8), c(0xE6FF9EC3), c(0xE6FFB3D1), c(0xE6F77FAE), c(0xE6FFD6E6))
            blossoms.forEachIndexed { i, b ->
                paint.color = tones[i % tones.size]
                canvas.drawCircle(b[0], b[1], b[2], paint)
                paint.color = tones[(i + 2) % tones.size]
                canvas.drawCircle(b[0] + b[2] * 0.45f, b[1] + b[2] * 0.3f, b[2] * 0.7f, paint)
            }
            // petals that have already fallen around the trunk
            paint.color = c(0xCCFFC2D8)
            repeat(26) {
                val px = x + (rnd.nextFloat() - 0.5f) * size * 1.9f
                val py = ground + rnd.nextFloat() * (height - ground).coerceAtLeast(2f)
                canvas.drawOval(px, py, px + size * 0.045f, py + size * 0.025f, paint)
            }
        }

        private fun triangle(canvas: Canvas, x: Float, top: Float, half: Float, bottom: Float) {
            val path = Path()
            path.moveTo(x, top)
            path.lineTo(x + half, bottom)
            path.lineTo(x - half, bottom)
            path.close()
            canvas.drawPath(path, paint)
        }

        private fun peaks(canvas: Canvas, color: Int, top: Float) {
            paint.color = color
            for (i in 0..4) triangle(canvas, width * i / 4f, height * (top + (i % 2) * 0.1f),
                width * 0.22f, height.toFloat())
        }

        private fun hills(canvas: Canvas, color: Int, base: Float, wave: Float) {
            val path = Path()
            path.moveTo(0f, height.toFloat())
            for (i in 0..40) path.lineTo(width * i / 40f, height * (base + sin(i / 5f + base * 9) * wave))
            path.lineTo(width.toFloat(), height.toFloat())
            path.close()
            paint.color = color
            canvas.drawPath(path, paint)
        }
    }

    private class Effects(context: Context, private val theme: Theme) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        // x, y (both 0..1), size, phase
        private val dots = List(if (theme.colors.isEmpty()) 0 else 90) {
            floatArrayOf(Random.nextFloat(), Random.nextFloat(), 2f + Random.nextFloat() * 4f, Random.nextFloat() * 6.28f)
        }
        private var last = SystemClock.uptimeMillis()

        override fun onDraw(canvas: Canvas) {
            canvas.drawColor(theme.tint)
            val now = SystemClock.uptimeMillis()
            val dt = ((now - last) / 1000f).coerceAtMost(0.05f)
            last = now
            val d = resources.displayMetrics.density
            dots.forEachIndexed { i, dot ->
                dot[1] = (dot[1] + theme.direction * dt * theme.speed * d * (dot[2] / 4f) / height.coerceAtLeast(1) + 1f) % 1f
                paint.color = theme.colors[i % theme.colors.size]
                val x = dot[0] * width + sin(now / 900f + dot[3]) * 8 * d
                val y = dot[1] * height
                val size = dot[2] * d * 0.6f
                if (theme.rain) {
                    paint.strokeWidth = 1.2f * d
                    canvas.drawLine(x, y, x - 2 * d, y + size * 6, paint)
                } else when (theme.scene) {
                    // only a few shooting stars, the rest stay still
                    Scene.SATURN -> if (i < 6) {
                        paint.strokeWidth = 1.5f * d
                        canvas.drawLine(x, y, x + 26 * d, y - 18 * d, paint)
                    } else canvas.drawCircle(dot[0] * width, dot[3] / 6.28f * height, size * 0.4f, paint)
                    Scene.SAKURA -> {
                        // a pink five-petal blossom that spins slowly while it falls
                        val r = size * 1.7f
                        canvas.save()
                        canvas.translate(x, y)
                        canvas.rotate((now / 25f + dot[3] * 57f) % 360f)
                        for (k in 0 until 5) {
                            canvas.rotate(72f)
                            canvas.drawOval(-r * 0.38f, -r * 1.05f, r * 0.38f, -r * 0.12f, paint)
                        }
                        paint.color = c(0xFFFFE08A)
                        canvas.drawCircle(0f, 0f, r * 0.17f, paint)
                        canvas.restore()
                    }
                    else -> canvas.drawCircle(x, y, size, paint)
                }
            }
            if (theme.scene == Scene.CHRISTMAS) {
                val bulbs = intArrayOf(c(0xFFFF4D4D), c(0xFFFFD24D), c(0xFF4DFF88), c(0xFF4DB8FF))
                for (i in 0..40) {
                    paint.color = bulbs[(i + (now / 600).toInt()) % bulbs.size]
                    canvas.drawCircle(width * i / 40f, (4 + 3 * sin(i * 1.3f)) * d, 2.5f * d, paint)
                }
            }
            if (dots.isNotEmpty()) postInvalidateOnAnimation()
        }
    }
}
