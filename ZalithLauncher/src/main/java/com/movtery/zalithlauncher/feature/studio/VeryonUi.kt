package com.movtery.zalithlauncher.feature.studio

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import com.movtery.zalithlauncher.ui.fragment.VersionsListFragment
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.ui.fragment.DownloadFragment
import com.movtery.zalithlauncher.ui.fragment.FragmentWithAnim
import com.movtery.zalithlauncher.utils.ZHTools
import net.kdt.pojavlaunch.MinecraftGLSurface
import net.kdt.pojavlaunch.customcontrols.ControlLayout
import net.kdt.pojavlaunch.customcontrols.mouse.Touchpad
import net.kdt.pojavlaunch.customcontrols.buttons.ControlInterface
import kotlin.math.abs

object VeryonUi {
    private fun dp(c: Context, v: Int) = (v * c.resources.displayMetrics.density).toInt()

    /** Drag anywhere; a tap without movement still clicks. The position is remembered. */
    @SuppressLint("ClickableViewAccessibility")
    fun draggable(view: View, key: String) {
        val p = view.context.getSharedPreferences("veryon_studio", Context.MODE_PRIVATE)
        view.translationX = p.getFloat(key + "_x", 0f)
        view.translationY = p.getFloat(key + "_y", 0f)
        var downX = 0f
        var downY = 0f
        var startX = 0f
        var startY = 0f
        var moved = false
        val slop = ViewConfiguration.get(view.context).scaledTouchSlop
        view.setOnTouchListener { v, e ->
            val dx = e.rawX - downX
            val dy = e.rawY - downY
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY
                    startX = v.translationX; startY = v.translationY
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(dx) > slop || abs(dy) > slop) moved = true
                    val parent = v.parent as? View
                    if (moved && parent != null) {
                        v.translationX = (startX + dx).coerceIn(-v.left.toFloat(), (parent.width - v.right).toFloat().coerceAtLeast(-v.left.toFloat()))
                        v.translationY = (startY + dy).coerceIn(-v.top.toFloat(), (parent.height - v.bottom).toFloat().coerceAtLeast(-v.top.toFloat()))
                    }
                }
                MotionEvent.ACTION_UP ->
                    if (moved) p.edit().putFloat(key + "_x", v.translationX).putFloat(key + "_y", v.translationY).apply()
                    else v.performClick()
            }
            true
        }
    }

    /** Turns the home menu into a vertical glass rail: Home, Versions, Mods, Controls, Folder, Run .jar, Logs. */
    @JvmStatic
    fun squareMenu(fragment: FragmentWithAnim, anyRow: View) {
        val menu = anyRow.parent as? LinearLayout ?: return
        val c = menu.context
        val w = dp(c, 46)
        val h = dp(c, 46)
        fun itemParams() = LinearLayout.LayoutParams(w, h).apply { setMargins(0, dp(c, 1), 0, dp(c, 1)) }
        fun fill(row: ViewGroup, iconRes: Int, label: String, selected: Boolean) {
            row.removeAllViews()
            val box = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
            box.addView(ImageView(c).apply {
                setImageResource(iconRes)
                setColorFilter(Color.WHITE)
            }, LinearLayout.LayoutParams(dp(c, 20), dp(c, 20)))
            box.addView(TextView(c).apply {
                text = label
                textSize = 8f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                maxLines = 1
                setPadding(0, dp(c, 1), 0, 0)
            }, LinearLayout.LayoutParams(-1, -2))
            row.addView(box, ViewGroup.LayoutParams(w, h))
            row.setPadding(0, 0, 0, 0)
            row.translationZ = 0f
            // the selected item is a round bubble, the others have no background
            row.background = if (selected) GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0x66FFFFFF)
                setStroke(dp(c, 2), 0x99FFFFFF.toInt())
            } else null
        }
        fun newRow() = LinearLayout(c).apply { isClickable = true; isFocusable = true }

        // existing rows keep their own click listeners
        val byId = { id: Int -> menu.findViewById<ViewGroup>(id) }
        byId(R.id.about_button)?.visibility = View.GONE
        byId(R.id.custom_control_button)?.let { fill(it, R.drawable.ic_menu_custom_controls, "Controls", false); it.layoutParams = itemParams() }
        byId(R.id.open_main_dir_button)?.let { fill(it, R.drawable.ic_folder, "Folder", false); it.layoutParams = itemParams() }
        byId(R.id.install_jar_button)?.let { fill(it, R.drawable.ic_java, "Run .jar", false); it.layoutParams = itemParams() }
        byId(R.id.share_logs_button)?.let { fill(it, R.drawable.ic_share, "Logs", false); it.layoutParams = itemParams() }

        val home = newRow().also { fill(it, R.drawable.ic_menu_home, "Home", true) }
        val versions = newRow().also { fill(it, R.drawable.ic_menu_versions, "Versions", false) }
        val mods = newRow().also { fill(it, R.drawable.ic_menu_mods, "Mods", false) }
        versions.setOnClickListener {
            ZHTools.swapFragmentWithAnim(fragment, VersionsListFragment::class.java, VersionsListFragment.TAG, null)
        }
        mods.setOnClickListener {
            ZHTools.swapFragmentWithAnim(fragment, DownloadFragment::class.java, DownloadFragment.TAG, null)
        }
        menu.addView(home, 0, itemParams())
        menu.addView(versions, 1, itemParams())
        menu.addView(mods, 2, itemParams())

        // rail container
        menu.setPadding(dp(c, 3), dp(c, 4), dp(c, 3), dp(c, 4))
        menu.background = GradientDrawable().apply {
            cornerRadius = dp(c, 16).toFloat()
            setColor(0x6B8E9CB8)
            setStroke(dp(c, 2), 0x73FFFFFF)
        }
        (menu.parent as? ViewGroup)?.let { sv ->
            menu.layoutParams = android.widget.FrameLayout.LayoutParams(-2, -2, Gravity.START or Gravity.CENTER_VERTICAL)
                .apply { setMargins(dp(c, 4), dp(c, 4), 0, dp(c, 4)) }
        }
    }

    @SuppressLint("UseSwitchCompatOrMaterialCode")
    fun addEffectSettings(a: Activity, content: ViewGroup) {
        val p = a.getSharedPreferences("veryon_launcher", Context.MODE_PRIVATE)
        val keys = listOf("theme", "snow", "rain", "sakura", "none")
        val names = listOf("Theme default", "Snow", "Rain", "Sakura", "None")
        val selected = keys.indexOf(p.getString("effects", "theme"))
        val picker = TextView(a).apply {
            text = "Launcher Effects: " + names.getOrElse(selected) { names[0] }
            setTextColor(Color.WHITE)
            setPadding(dp(a, 14), dp(a, 12), dp(a, 14), dp(a, 12))
            background = VeryonGlass.glass(dp(a, 18).toFloat())
            setOnClickListener {
                VeryonGlass.show(a, "Launcher Effects", names, selected) { i ->
                    p.edit().putString("effects", keys[i]).apply()
                    a.recreate()
                }
            }
        }
        val off = Switch(a).apply {
            text = "Disable Launcher Effects"
            setTextColor(Color.WHITE)
            setPadding(dp(a, 14), dp(a, 12), dp(a, 14), dp(a, 12))
            background = VeryonGlass.glass(dp(a, 18).toFloat())
            isChecked = p.getBoolean("disable_effects", false)
            setOnCheckedChangeListener { _, checked ->
                p.edit().putBoolean("disable_effects", checked).apply()
                a.recreate()
            }
        }
        content.addView(picker, 0, ViewGroup.LayoutParams(-1, -2))
        content.addView(off, 1, ViewGroup.LayoutParams(-1, -2))
    }

    private const val PINK = 0xFFFF7EB6.toInt()
    private const val TEAL = 0xFF7FDBC4.toInt()

    private fun studioPrefs(c: Context) = c.getSharedPreferences("veryon_studio", Context.MODE_PRIVATE)

    private fun sectionHeader(c: Context, title: String): View = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        addView(TextView(c).apply {
            text = title
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(PINK)
            setPadding(0, dp(c, 12), 0, dp(c, 2))
        }, LinearLayout.LayoutParams(-1, -2))
        addView(View(c).apply { setBackgroundColor(0x33FFFFFF) }, LinearLayout.LayoutParams(-1, dp(c, 1)))
    }

    private fun card(c: Context) = LinearLayout(c).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundResource(R.drawable.glass_menu_item)
        setPadding(dp(c, 10), dp(c, 9), dp(c, 10), dp(c, 9))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(c, 7) }
    }

    private fun label(c: Context, text: String) = TextView(c).apply {
        this.text = text
        textSize = 13f
        setTypeface(typeface, android.graphics.Typeface.BOLD)
        setTextColor(Color.WHITE)
    }

    /** A card with a label and a teal switch, like the reference menu. */
    @SuppressLint("UseSwitchCompatOrMaterialCode")
    private fun switchRow(c: Context, text: String, checked: Boolean, onChange: (Boolean) -> Unit): Pair<View, Switch> {
        val row = card(c)
        row.addView(label(c, text), LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(c, 8) })
        val sw = Switch(c).apply {
            val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
            trackTintList = ColorStateList(states, intArrayOf(TEAL, 0x66FFFFFF))
            thumbTintList = ColorStateList(states, intArrayOf(Color.WHITE, 0xFFD0D6DC.toInt()))
            isChecked = checked
            setOnCheckedChangeListener { _, v -> onChange(v) }
        }
        row.addView(sw)
        row.setOnClickListener { sw.toggle() }
        return Pair(row, sw)
    }

    /** A card with a label and a pink value pill that opens a picker. */
    private fun valueRow(c: Context, text: String, value: String, onClick: (TextView) -> Unit): View {
        val row = card(c)
        row.addView(label(c, text), LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(c, 8) })
        val pill = TextView(c).apply {
            this.text = value
            textSize = 12f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(PINK)
            setPadding(dp(c, 10), dp(c, 4), dp(c, 10), dp(c, 4))
            background = GradientDrawable().apply {
                cornerRadius = dp(c, 14).toFloat()
                setColor(0x4D1B2C3C)
                setStroke(dp(c, 1), 0x66FFFFFF)
            }
        }
        row.addView(pill)
        row.setOnClickListener { onClick(pill) }
        return row
    }

    private fun note(c: Context, text: String) = TextView(c).apply {
        this.text = text
        textSize = 11f
        setTextColor(0xCCFFFFFF.toInt())
        setPadding(dp(c, 2), dp(c, 6), dp(c, 2), dp(c, 2))
    }

    private fun pickValue(a: Activity, title: String, values: List<Int>, suffix: String, key: String, def: Int, pill: TextView) {
        VeryonGlass.show(a, title, values.map { "$it$suffix" }, values.indexOf(studioPrefs(a).getInt(key, def))) { i ->
            studioPrefs(a).edit().putInt(key, values[i]).apply()
            pill.text = "${values[i]}$suffix"
        }
    }

    /**
     * The "Screen recording" block. It is the same in the in-game Game Menu and in the launcher
     * settings, and both read and write the same preferences.
     */
    @JvmStatic
    fun recordingViews(a: Activity, game: MinecraftGLSurface?, pad: Touchpad?): List<View> {
        val p = studioPrefs(a)
        val out = ArrayList<View>()
        out += sectionHeader(a, "Screen recording")
        if (game != null && pad != null) {
            val state = valueRow(a, "Recording", if (VeryonStudio.isRecording()) "Stop" else "Start") { pill ->
                VeryonStudio.toggleRecording(a, game, pad)
                pill.text = if (VeryonStudio.isRecording()) "Stop" else "Start"
            }
            val pill = ((state as ViewGroup).getChildAt(1)) as TextView
            VeryonStudio.stateListener = { pill.post { pill.text = if (VeryonStudio.isRecording()) "Stop" else "Start" } }
            out += state
        }
        out += switchRow(a, "Record button", p.getBoolean("record_button", true)) { on ->
            p.edit().putBoolean("record_button", on).apply()
            if (game != null && pad != null) VeryonStudio.setRecordButtonVisible(a, game, pad, on)
        }.first
        out += switchRow(a, "Noise suppression", p.getBoolean("noise", false)) { p.edit().putBoolean("noise", it).apply() }.first
        out += switchRow(a, "Record game sound (asks permission)", p.getBoolean("game_sound", false)) { p.edit().putBoolean("game_sound", it).apply() }.first
        out += switchRow(a, "Record microphone", p.getBoolean("mic", false)) { p.edit().putBoolean("mic", it).apply() }.first
        out += valueRow(a, "Video quality", "${p.getInt("res", 1080)}p") { pill ->
            pickValue(a, "Video quality", listOf(480, 720, 1080, 1440), "p", "res", 1080, pill)
        }
        out += valueRow(a, "Video FPS", "${p.getInt("fps", 60)} FPS") { pill ->
            pickValue(a, "Video FPS", listOf(30, 60, 90, 120), " FPS", "fps", 60, pill)
        }
        out += valueRow(a, "Bitrate", "${p.getInt("mbps", 16)} Mbps") { pill ->
            pickValue(a, "Bitrate", listOf(4, 16, 30, 40, 50, 60, 80, 100), " Mbps", "mbps", 16, pill)
        }
        val shapes = listOf("As shown", "16:9", "4:3", "1:1")
        out += valueRow(a, "Video shape", shapes[p.getInt("shape", 0).coerceIn(0, 3)]) { pill ->
            VeryonGlass.show(a, "Video shape", shapes, p.getInt("shape", 0)) { i ->
                p.edit().putInt("shape", i).apply()
                pill.text = shapes[i]
            }
        }
        out += switchRow(a, "Cursor in recording", p.getBoolean("cursor", true)) { p.edit().putBoolean("cursor", it).apply() }.first
        out += note(a, "Recording starts at once and shows only the game picture. Game sound needs a one-time Android permission, so it is off by default.")
        return out
    }

    /** Adds the recording options to the launcher settings page. */
    @JvmStatic
    fun addRecordingSettings(a: Activity, content: ViewGroup) {
        recordingViews(a, null, null).forEach { content.addView(it) }
    }

    private fun applyControlAlpha(controls: ControlLayout) {
        val p = studioPrefs(controls.context)
        val percent = if (p.getBoolean("hide_controls", false)) 100 else p.getInt("button_transparency", 0)
        // only the on-screen control buttons fade; the game picture and the touchpad stay untouched
        for (i in 0 until controls.childCount) {
            val child = controls.getChildAt(i)
            if (child is ControlInterface) child.alpha = child.properties.opacity * (1f - percent / 100f)
        }
    }

    /**
     * Adds what the reference Game Menu has and this one lacked: resolution presets, the Controls
     * block and the Screen recording block. [content] is the menu's list, [resolutionRow] the row with
     * the custom width and height.
     */
    @JvmStatic
    fun addGameMenuExtras(
        a: Activity, content: ViewGroup, resolutionRow: View,
        game: MinecraftGLSurface, pad: Touchpad, controls: ControlLayout
    ) {
        val c = a as Context
        val p = studioPrefs(c)

        // Resolution presets, placed under the custom width/height row
        var strongSwitch: Switch? = null
        var weakSwitch: Switch? = null
        var busy = false
        fun sync() {
            busy = true
            val res = VeryonStudio.gameResolution(c)
            strongSwitch?.isChecked = res != null && res[0] == 1920 && res[1] == 1080
            weakSwitch?.isChecked = VeryonStudio.isLowEnd(c)
            busy = false
        }
        val strong = switchRow(c, "For strong phone (1920 x 1080)", false) { on ->
            if (busy) return@switchRow
            if (on) VeryonStudio.applyGameResolution(game, 1920, 1080) else VeryonStudio.applyGameResolution(game, 0, 0)
            sync()
        }
        val weak = switchRow(c, "For weak phone (1280 x 720)", false) { on ->
            if (busy) return@switchRow
            VeryonStudio.setLowEnd(game, on)
            sync()
        }
        strongSwitch = strong.second
        weakSwitch = weak.second
        sync()
        val at = content.indexOfChild(resolutionRow).let { if (it < 0) content.childCount else it + 1 }
        content.addView(strong.first, at)
        content.addView(weak.first, at + 1)

        // Controls
        content.addView(sectionHeader(c, "Controls"))
        val anchor = View(c)
        content.addView(anchor, ViewGroup.LayoutParams(-1, 0))
        addButtonTransparency(anchor, controls)
        content.addView(switchRow(c, "Hide controls on screen", p.getBoolean("hide_controls", false)) { on ->
            p.edit().putBoolean("hide_controls", on).apply()
            applyControlAlpha(controls)
        }.first)
        content.addView(note(c, "Hidden controls still work when you touch them. The recording never contains controls."))
        pad.setCursorHiddenOnScreen(p.getBoolean("hide_cursor", false))
        content.addView(switchRow(c, "Hide mouse cursor on screen", p.getBoolean("hide_cursor", false)) { on ->
            p.edit().putBoolean("hide_cursor", on).apply()
            pad.setCursorHiddenOnScreen(on)
        }.first)

        // Performance
        content.addView(sectionHeader(c, "Performance"))
        content.addView(switchRow(c, com.movtery.zalithlauncher.feature.performance.GpuBoostUi.MALI_SWITCH_TITLE,
            com.movtery.zalithlauncher.feature.performance.GpuBoost.isBoost(c,
                com.movtery.zalithlauncher.feature.performance.GpuBoost.Vendor.MALI)) { on ->
            com.movtery.zalithlauncher.feature.performance.GpuBoost.setBoost(c,
                com.movtery.zalithlauncher.feature.performance.GpuBoost.Vendor.MALI, on)
            if (on) com.movtery.zalithlauncher.feature.performance.GpuBoost.applyLive(a)
            android.widget.Toast.makeText(c, if (on) "Fps Boost on. Full effect from the next game start"
                else "Fps Boost off. Your graphics options come back on the next game start",
                android.widget.Toast.LENGTH_SHORT).show()
        }.first)
        content.addView(note(c, "Only for phones with a Mali GPU. More options: launcher Settings > Veryon Performance."))

        // Screen recording
        recordingViews(a, game, pad).forEach { content.addView(it) }
    }

    /** 0 shows the controls fully, 100 hides them. */
    @JvmStatic
    fun addButtonTransparency(anchor: View, controls: ControlLayout) {
        val parent = anchor.parent as? ViewGroup ?: return
        val c = anchor.context
        val p = studioPrefs(c)
        val value = p.getInt("button_transparency", 0)
        controls.setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
            override fun onChildViewAdded(parent: View, child: View) {
                if (child is ControlInterface) applyControlAlpha(controls)
            }
            override fun onChildViewRemoved(parent: View, child: View) {}
        })
        applyControlAlpha(controls)
        val title = TextView(c).apply {
            text = "Button transparency: $value %"
            textSize = 13f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        val bar = SeekBar(c).apply {
            max = 100
            progress = value
            progressTintList = ColorStateList.valueOf(PINK)
            thumbTintList = ColorStateList.valueOf(PINK)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, v: Int, fromUser: Boolean) {
                    p.edit().putInt("button_transparency", v).apply()
                    applyControlAlpha(controls)
                    title.text = "Button transparency: $v %"
                }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
        }
        val box = card(c).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
            addView(title, LinearLayout.LayoutParams(-1, -2))
            addView(bar, LinearLayout.LayoutParams(-1, -2))
        }
        parent.addView(box, parent.indexOfChild(anchor) + 1)
    }
}
