package com.movtery.zalithlauncher.feature.performance

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.feature.performance.GpuBoost.Vendor

/** The Mali and FreeDreno menus of the launcher settings, and the "Fps Boost(Mali GPU Only)" switch. */
object GpuBoostUi {
    const val MALI_SWITCH_TITLE = "Fps Boost(Mali GPU Only)"

    private fun dp(c: Context, v: Int) = (v * c.resources.displayMetrics.density).toInt()

    @SuppressLint("UseSwitchCompatOrMaterialCode")
    private fun switchView(c: Context, title: String, summary: String?, checked: Boolean, onChange: (Boolean) -> Unit): LinearLayout {
        val text = ContextCompat.getColor(c, R.color.black_or_white)
        val sw = Switch(c).apply {
            this.text = title
            textSize = 15f
            setTextColor(text)
            isChecked = checked
            setOnCheckedChangeListener { _, on -> onChange(on) }
        }
        return LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(c, 12), dp(c, 8), dp(c, 12), dp(c, 8))
            addView(sw, LinearLayout.LayoutParams(-1, -2))
            if (summary != null) addView(TextView(c).apply {
                this.text = summary
                textSize = 12f
                setTextColor(text and 0x00FFFFFF or 0xB3000000.toInt())
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(c, 2) })
        }
    }

    /** One card with a master switch and the sub options of a vendor. */
    private fun section(c: Context, v: Vendor, title: String, note: String): LinearLayout {
        val card = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.background_card)
            setPadding(dp(c, 2), dp(c, 12), dp(c, 2), dp(c, 12))
        }
        card.addView(TextView(c).apply {
            text = title
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(c, R.color.settings_category))
            setPadding(dp(c, 12), 0, dp(c, 12), dp(c, 2))
        })
        card.addView(TextView(c).apply {
            text = note
            textSize = 12f
            setTextColor(ContextCompat.getColor(c, R.color.black_or_white) and 0x00FFFFFF or 0xB3000000.toInt())
            setPadding(dp(c, 12), 0, dp(c, 12), dp(c, 4))
        })
        val subs = ArrayList<LinearLayout>()
        card.addView(switchView(c, "Fps Boost", "Master switch. Turns on everything below. Full effect from the next game start.",
            GpuBoost.isBoost(c, v)) { on ->
            GpuBoost.setBoost(c, v, on)
            subs.forEach { it.alpha = if (on) 1f else 0.45f }
        })
        for (o in GpuBoost.OPTIONS) {
            val row = switchView(c, o.title, o.summary, GpuBoost.isOption(c, v, o)) { on -> GpuBoost.setOption(c, v, o, on) }
            row.alpha = if (GpuBoost.isBoost(c, v)) 1f else 0.45f
            subs += row
            card.addView(row)
        }
        return card
    }

    /** Adds the Mali menu and the FreeDreno menu to [container] (the Veryon Performance page). */
    @JvmStatic
    fun addSections(c: Context, container: ViewGroup) {
        val gpu = GpuBoost.gpuName(c)
        val params = { LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(c, 12) } }
        container.addView(section(c, Vendor.MALI, "Mali GPU settings",
            "Your GPU: $gpu. This menu only works on Mali phones."), params())
        container.addView(section(c, Vendor.ADRENO, "FreeDreno (Adreno) GPU settings",
            "Your GPU: $gpu. This menu only works on Adreno phones."), params())
    }

    /** The "Fps Boost(Mali GPU Only)" switch for the launcher Game settings page. */
    @JvmStatic
    fun maliSwitch(c: Context): LinearLayout =
        switchView(c, MALI_SWITCH_TITLE,
            "Raises the frame rate on Mali GPUs. Full effect from the next game start.",
            GpuBoost.isBoost(c, Vendor.MALI)) { on -> GpuBoost.setBoost(c, Vendor.MALI, on) }
}
