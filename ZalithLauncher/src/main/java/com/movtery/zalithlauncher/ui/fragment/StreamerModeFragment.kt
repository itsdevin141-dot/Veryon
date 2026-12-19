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
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.feature.streamer.StreamerWidget
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.ui.theme.ThemeManager
import java.io.File
import java.util.UUID

class StreamerModeFragment : Fragment() {

    companion object {
        const val TAG = "StreamerModeFragment"
    }

    private lateinit var contentLayout: LinearLayout
    private lateinit var widgetListContainer: LinearLayout
    private var pendingImageWidgetId: String? = null

    private val imagePickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri ->
                val destPath = copyImageToAppDir(uri)
                pendingImageWidgetId?.let { id ->
                    val newWidget = StreamerWidget(
                        id = id,
                        type = StreamerWidget.WidgetType.IMAGE,
                        imagePath = destPath,
                        x = 0.1f, y = 0.1f,
                        width = 200, height = 200
                    )
                    addWidgetToList(newWidget)
                    saveWidget(newWidget)
                }
                pendingImageWidgetId = null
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
            setPadding(36, 36, 36, 36)
        }
        buildUI()
        val d = resources.displayMetrics.density
        val card = ScrollView(requireContext()).apply {
            setBackgroundResource(R.drawable.glass_panel)
            clipToOutline = true
            isClickable = true
            addView(contentLayout)
        }
        return FrameLayout(requireContext()).apply {
            // tap outside the card to close it
            setOnClickListener { parentFragmentManager.popBackStack() }
            val width = minOf((300 * d).toInt(), resources.displayMetrics.widthPixels * 2 / 3)
            addView(card, FrameLayout.LayoutParams(width, -2, android.view.Gravity.END or android.view.Gravity.CENTER_VERTICAL).apply {
                setMargins(0, (12 * d).toInt(), (12 * d).toInt(), (12 * d).toInt())
            })
        }
    }

    private fun buildUI() {
        val colors = ThemeManager.getThemeColors()

        // Title
        TextView(requireContext()).apply {
            text = "Streamer Mode"
            textSize = 22f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, 0, 0, 16)
            contentLayout.addView(this)
        }

        // Enable toggle
        val enableRow = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 8, 0, 8)
        }
        TextView(requireContext()).apply {
            text = "Enable Streamer Mode"
            textSize = 16f
            setTextColor(0xFFFFFFFF.toInt())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            enableRow.addView(this)
        }
        Switch(requireContext()).apply {
            isChecked = AllSettings.streamerModeEnabled.getValue()
            setOnCheckedChangeListener { _, checked ->
                AllSettings.streamerModeEnabled.put(checked).save()
            }
            enableRow.addView(this)
        }
        contentLayout.addView(enableRow)

        // Divider
        View(requireContext()).apply {
            setBackgroundColor(colors.accent)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 2
            ).apply { setMargins(0, 16, 0, 16) }
            contentLayout.addView(this)
        }

        // Add Text Widget button
        Button(requireContext()).apply {
            text = "+ Add Text Widget"
            setBackgroundResource(R.drawable.background_item)
            setTextColor(0xFFFFFFFF.toInt())
            setOnClickListener { showAddTextWidgetDialog() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, 12) }
            contentLayout.addView(this)
        }

        // Add Image Widget button
        Button(requireContext()).apply {
            text = "+ Add Image Widget"
            setBackgroundResource(R.drawable.background_item)
            setTextColor(0xFFFFFFFF.toInt())
            setOnClickListener { pickImageForWidget() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, 16) }
            contentLayout.addView(this)
        }

        // Widgets list title
        TextView(requireContext()).apply {
            text = "Active Widgets"
            textSize = 16f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, 0, 0, 8)
            contentLayout.addView(this)
        }

        // Widget list container
        widgetListContainer = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
        }
        contentLayout.addView(widgetListContainer)

        // Load existing widgets
        val existingWidgets = StreamerWidget.parseList(AllSettings.streamerWidgets.getValue())
        existingWidgets.forEach { addWidgetToList(it) }
    }

    private fun showAddTextWidgetDialog() {
        val colors = ThemeManager.getThemeColors()
        val input = EditText(requireContext()).apply {
            hint = "Enter widget text..."
            setTextColor(0xFFFFFFFF.toInt())
            setHintTextColor(0x88FFFFFF.toInt())
            setPadding(16, 16, 16, 16)
        }

        android.app.AlertDialog.Builder(requireContext())
            .setTitle("Add Text Widget")
            .setView(input)
            .setPositiveButton("Add") { _, _ ->
                val text = input.text.toString().ifEmpty { "Widget" }
                val widget = StreamerWidget(
                    id = UUID.randomUUID().toString(),
                    type = StreamerWidget.WidgetType.TEXT,
                    text = text,
                    x = 0.1f, y = 0.1f,
                    width = 300, height = 80
                )
                addWidgetToList(widget)
                saveWidget(widget)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun pickImageForWidget() {
        pendingImageWidgetId = UUID.randomUUID().toString()
        val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        imagePickerLauncher.launch(intent)
    }

    private fun copyImageToAppDir(uri: Uri): String {
        val dir = File(requireContext().filesDir, "streamer_widgets")
        dir.mkdirs()
        val dest = File(dir, "${UUID.randomUUID()}.png")
        requireContext().contentResolver.openInputStream(uri)?.use { input ->
            dest.outputStream().use { output -> input.copyTo(output) }
        }
        return dest.absolutePath
    }

    private fun addWidgetToList(widget: StreamerWidget) {
        val colors = ThemeManager.getThemeColors()
        val row = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(12, 12, 12, 12)
            setBackgroundColor(0x22FFFFFF)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 4, 0, 4) }
        }

        val icon = TextView(requireContext()).apply {
            text = if (widget.type == StreamerWidget.WidgetType.TEXT) "Text" else "Image"
            textSize = 11f
            setPadding(0, 0, 12, 0)
        }
        row.addView(icon)

        val label = TextView(requireContext()).apply {
            text = if (widget.type == StreamerWidget.WidgetType.TEXT) widget.text else "Image Widget"
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        row.addView(label)

        val deleteBtn = Button(requireContext()).apply {
            text = "X"
            textSize = 12f
            setBackgroundColor(0xFFCC0000.toInt())
            setTextColor(0xFFFFFFFF.toInt())
            layoutParams = LinearLayout.LayoutParams(80, 70)
            setOnClickListener {
                removeWidget(widget.id)
                widgetListContainer.removeView(row)
            }
        }
        row.addView(deleteBtn)

        widgetListContainer.addView(row)
    }

    private fun saveWidget(widget: StreamerWidget) {
        val current = StreamerWidget.parseList(AllSettings.streamerWidgets.getValue())
        current.removeAll { it.id == widget.id }
        current.add(widget)
        AllSettings.streamerWidgets.put(StreamerWidget.toJsonString(current)).save()
    }

    private fun removeWidget(id: String) {
        val current = StreamerWidget.parseList(AllSettings.streamerWidgets.getValue())
        current.removeAll { it.id == id }
        AllSettings.streamerWidgets.put(StreamerWidget.toJsonString(current)).save()
    }
}
