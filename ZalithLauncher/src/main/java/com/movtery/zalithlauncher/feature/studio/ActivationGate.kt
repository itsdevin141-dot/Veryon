package com.movtery.zalithlauncher.feature.studio

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Asks for an activation code on first launch. The code is checked on your own server, which
 * remembers the first device that used it and rejects every other device.
 * While [SERVER] still holds the placeholder, the gate is off (so test builds open normally).
 */
object ActivationGate {
    /** Put the address of your activation server here, for example https://veryon.yourname.workers.dev */
    private const val SERVER = "https://REPLACE_WITH_YOUR_SERVER"

    private var dialog: Dialog? = null

    private fun prefs(c: Context) = c.getSharedPreferences("veryon_activation", Context.MODE_PRIVATE)

    private fun deviceId(c: Context): String {
        val raw = Settings.Secure.getString(c.contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown"
        return MessageDigest.getInstance("SHA-256").digest(("veryon:" + raw).toByteArray())
            .joinToString("") { "%02x".format(it) }.take(32)
    }

    private fun isActivated(c: Context) = SERVER.contains("REPLACE_WITH") || prefs(c).getString("device", null) == deviceId(c)

    @JvmStatic
    fun check(a: Activity) {
        if (isActivated(a) || dialog?.isShowing == true || a.isFinishing) return
        val d = a.resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val box = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(22), px(20), px(22), px(20))
            background = VeryonGlass.glass(px(28).toFloat())
        }
        box.addView(TextView(a).apply { text = "Veryon Launcher 1.0"; textSize = 20f; setTextColor(Color.WHITE) })
        box.addView(TextView(a).apply {
            text = "Enter your activation code"
            setTextColor(0xCCFFFFFF.toInt())
            setPadding(0, px(6), 0, px(12))
        })
        val input = EditText(a).apply {
            hint = "VRY-XXXX-XXXX-XXXX-XXXX"
            setTextColor(Color.WHITE)
            setHintTextColor(0x88FFFFFF.toInt())
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            isSingleLine = true
        }
        box.addView(input, LinearLayout.LayoutParams(-1, -2))
        val status = TextView(a).apply { setTextColor(0xFFFFB4B4.toInt()); setPadding(0, px(8), 0, 0) }
        box.addView(status)
        val button = TextView(a).apply {
            text = "Activate"
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(px(14), px(12), px(14), px(12))
            background = VeryonGlass.glass(px(20).toFloat())
        }
        box.addView(button, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(14) })

        val dlg = Dialog(a)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dlg.setCancelable(false)
        dlg.setContentView(box)
        button.setOnClickListener {
            val code = input.text.toString().uppercase().filter { it.isLetterOrDigit() }
            if (code.length < 8) { status.text = "Invalid code"; return@setOnClickListener }
            button.isEnabled = false
            status.setTextColor(0xCCFFFFFF.toInt())
            status.text = "Checking…"
            val device = deviceId(a)
            Thread {
                val result = runCatching { request(code, device) }.getOrElse { "offline" }
                a.runOnUiThread {
                    button.isEnabled = true
                    if (result == "ok") {
                        prefs(a).edit().putString("device", device).putString("code", code).apply()
                        dlg.dismiss()
                    } else {
                        status.setTextColor(0xFFFFB4B4.toInt())
                        status.text = when (result) {
                            "used" -> "This code is already used on another device"
                            "invalid" -> "Invalid code"
                            else -> "Could not reach the server, check your internet"
                        }
                    }
                }
            }.start()
        }
        dialog = dlg
        dlg.show()
        dlg.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(minOf(px(340), a.resources.displayMetrics.widthPixels * 9 / 10), ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }

    private fun request(code: String, device: String): String {
        val conn = URL("$SERVER/activate").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 10000
            conn.readTimeout = 10000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(JSONObject().put("code", code).put("device", device).toString().toByteArray()) }
            val body = (if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.readText() ?: return "offline"
            val json = JSONObject(body)
            return if (json.optBoolean("ok")) "ok" else json.optString("error", "invalid")
        } finally {
            conn.disconnect()
        }
    }
}
