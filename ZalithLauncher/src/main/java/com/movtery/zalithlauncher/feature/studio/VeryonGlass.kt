package com.movtery.zalithlauncher.feature.studio

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import com.movtery.zalithlauncher.ui.theme.ThemeManager
import android.os.Build
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.movtery.zalithlauncher.R

/** Small glass panel docked to the right edge. */
object VeryonGlass {
    fun glass(radius: Float) = GradientDrawable(GradientDrawable.Orientation.TL_BR,
        intArrayOf(0xA6587890.toInt(), 0x8C18354C.toInt(), 0xA630506A.toInt())).apply {
        cornerRadius = radius
        setStroke(2, 0xB3FFFFFF.toInt())
    }

    fun show(a: Activity, title: String, items: List<String>, selected: Int = -1, onPick: (Int) -> Unit): Dialog {
        val d = a.resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val dialog = Dialog(a)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val list = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(14), px(14), px(14), px(14))
        }
        fun text(value: String, size: Float) = TextView(a).apply {
            text = value
            textSize = size
            setTextColor(Color.WHITE)
            setPadding(px(14), px(9), px(14), px(9))
        }
        list.addView(text(title, 18f))
        items.forEachIndexed { i, label ->
            val row = text(label, 14f).apply {
                background = glass(px(20).toFloat()).apply {
                    if (i == selected) setStroke(px(2), ThemeManager.getThemeColors().accent)
                }
                isSelected = i == selected
                setOnClickListener { dialog.dismiss(); onPick(i) }
            }
            list.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(6) })
        }
        dialog.setContentView(ScrollView(a).apply {
            background = glass(px(30).toFloat())
            clipToOutline = true
            addView(list)
        })
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            val width = minOf(px(280), a.resources.displayMetrics.widthPixels * 2 / 3)
            setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
            attributes = attributes.apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL; x = px(12) }
            // real blur behind the panel where the device supports it
            if (Build.VERSION.SDK_INT >= 31) setBackgroundBlurRadius(px(30))
        }
        return dialog
    }
}
