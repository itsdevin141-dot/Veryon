package com.movtery.zalithlauncher.ui.fragment

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.ui.theme.ThemeManager
import java.io.File

class ThemeSettingsFragment : Fragment() {

    companion object {
        const val TAG = "ThemeSettingsFragment"
    }

    private lateinit var contentLayout: LinearLayout

    private val mediaPickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri ->
                val path = copyMediaToAppDir(uri)
                val type = if (isVideo(uri)) "video" else "image"
                AllSettings.customBackgroundPath.put(path).save()
                AllSettings.customBackgroundType.put(type).save()
                Toast.makeText(requireContext(), "Background updated!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        contentLayout = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            val colors = ThemeManager.getThemeColors()
            setBackgroundColor(colors.background)
        }
        buildUI()
        return contentLayout
    }

    private fun buildUI() {
        val colors = ThemeManager.getThemeColors()

        // Title
        TextView(requireContext()).apply {
            text = "Launcher Theme"
            textSize = 22f
            setTextColor(colors.text)
            setPadding(0, 0, 0, 24)
            contentLayout.addView(this)
        }

        // Theme buttons
        val themes = listOf(
            Triple(ThemeManager.THEME_OCEAN, "Ocean Theme", 0xFF0EA5E9.toInt()),
            Triple(ThemeManager.THEME_RED, "Red Theme", 0xFFCC0000.toInt()),
            Triple(ThemeManager.THEME_YELLOW, "Yellow Theme", 0xFFCCA000.toInt()),
            Triple(ThemeManager.THEME_GREEN, "Green Theme", 0xFF008B00.toInt())
        )

        themes.forEach { (key, label, color) ->
            Button(requireContext()).apply {
                text = label
                textSize = 16f
                setBackgroundColor(color)
                setTextColor(0xFFFFFFFF.toInt())
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 0, 12) }
                layoutParams = lp
                if (ThemeManager.getCurrentTheme() == key) {
                    alpha = 1.0f
                    text = "✓ $label (Active)"
                } else {
                    alpha = 0.65f
                }
                setOnClickListener {
                    ThemeManager.setTheme(key)
                    Toast.makeText(
                        requireContext(),
                        "Theme changed! Restart to apply fully.",
                        Toast.LENGTH_SHORT
                    ).show()
                    // Refresh
                    contentLayout.removeAllViews()
                    buildUI()
                }
                contentLayout.addView(this)
            }
        }

        // Divider
        View(requireContext()).apply {
            setBackgroundColor(colors.accent)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 2
            ).apply { setMargins(0, 16, 0, 16) }
            contentLayout.addView(this)
        }

        // Background section
        TextView(requireContext()).apply {
            text = "Launcher Background"
            textSize = 18f
            setTextColor(colors.text)
            setPadding(0, 0, 0, 12)
            contentLayout.addView(this)
        }

        val currentType = AllSettings.customBackgroundType.getValue()
        val currentPath = AllSettings.customBackgroundPath.getValue()

        if (currentPath.isNotEmpty() && currentType != "none") {
            TextView(requireContext()).apply {
                text = "Current: $currentType background set ✓"
                setTextColor(0xFF00CC00.toInt())
                textSize = 13f
                setPadding(0, 0, 0, 8)
                contentLayout.addView(this)
            }
        }

        Button(requireContext()).apply {
            text = "Set Image Background"
            setBackgroundColor(colors.accent)
            setTextColor(0xFFFFFFFF.toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, 12) }
            setOnClickListener {
                val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
                mediaPickerLauncher.launch(intent)
            }
            contentLayout.addView(this)
        }

        Button(requireContext()).apply {
            text = "Set Video Background"
            setBackgroundColor(colors.accent)
            setTextColor(0xFFFFFFFF.toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, 12) }
            setOnClickListener {
                val intent = Intent(Intent.ACTION_PICK, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
                intent.type = "video/*"
                mediaPickerLauncher.launch(intent)
            }
            contentLayout.addView(this)
        }

        if (currentPath.isNotEmpty()) {
            Button(requireContext()).apply {
                text = "✕ Remove Background"
                setBackgroundColor(0xFF660000.toInt())
                setTextColor(0xFFFFFFFF.toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 0, 12) }
                setOnClickListener {
                    AllSettings.customBackgroundPath.put("").save()
                    AllSettings.customBackgroundType.put("none").save()
                    contentLayout.removeAllViews()
                    buildUI()
                }
                contentLayout.addView(this)
            }
        }
    }

    private fun copyMediaToAppDir(uri: Uri): String {
        val dir = File(requireContext().filesDir, "launcher_bg")
        dir.mkdirs()
        val ext = if (isVideo(uri)) "mp4" else "jpg"
        val dest = File(dir, "background.$ext")
        requireContext().contentResolver.openInputStream(uri)?.use { input ->
            dest.outputStream().use { output -> input.copyTo(output) }
        }
        return dest.absolutePath
    }

    private fun isVideo(uri: Uri): Boolean {
        val type = requireContext().contentResolver.getType(uri) ?: return false
        return type.startsWith("video")
    }
}
