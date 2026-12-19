package com.movtery.zalithlauncher.feature.streamer

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.movtery.zalithlauncher.setting.AllSettings
import java.io.File

class StreamerOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val widgets: MutableList<StreamerWidget> = mutableListOf()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var editMode = false
    private var draggedWidget: StreamerWidget? = null
    private var dragOffsetX = 0f
    private var dragOffsetY = 0f

    init {
        loadWidgets()
    }

    fun loadWidgets() {
        widgets.clear()
        val json = AllSettings.streamerWidgets.getValue()
        widgets.addAll(StreamerWidget.parseList(json))
        invalidate()
    }

    fun saveWidgets() {
        AllSettings.streamerWidgets.put(StreamerWidget.toJsonString(widgets)).save()
    }

    fun setEditMode(enabled: Boolean) {
        editMode = enabled
        invalidate()
    }

    fun addWidget(widget: StreamerWidget) {
        widgets.add(widget)
        saveWidgets()
        invalidate()
    }

    fun removeWidget(id: String) {
        widgets.removeAll { it.id == id }
        saveWidgets()
        invalidate()
    }

    fun getWidgets(): List<StreamerWidget> = widgets.toList()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!AllSettings.streamerModeEnabled.getValue()) return

        for (widget in widgets) {
            if (!widget.visible) continue
            val px = widget.x * width
            val py = widget.y * height
            val rect = RectF(px, py, px + widget.width, py + widget.height)

            // background
            paint.color = widget.backgroundColor
            canvas.drawRoundRect(rect, 12f, 12f, paint)

            when (widget.type) {
                StreamerWidget.WidgetType.TEXT -> {
                    textPaint.color = widget.textColor
                    textPaint.textSize = widget.textSize * resources.displayMetrics.scaledDensity
                    textPaint.textAlign = Paint.Align.LEFT
                    val textY = py + widget.height / 2f + textPaint.textSize / 3f
                    canvas.drawText(widget.text, px + 12f, textY, textPaint)
                }
                StreamerWidget.WidgetType.IMAGE -> {
                    if (widget.imagePath.isNotEmpty()) {
                        try {
                            val bmp = BitmapFactory.decodeFile(widget.imagePath)
                            if (bmp != null) {
                                canvas.drawBitmap(bmp, null, rect, paint)
                            }
                        } catch (_: Exception) {}
                    }
                }
            }

            // edit mode border
            if (editMode) {
                paint.color = Color.RED
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 3f
                canvas.drawRoundRect(rect, 12f, 12f, paint)
                paint.style = Paint.Style.FILL
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!editMode && !AllSettings.streamerModeEnabled.getValue()) return false

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                draggedWidget = findWidgetAt(event.x, event.y)
                draggedWidget?.let {
                    dragOffsetX = event.x - it.x * width
                    dragOffsetY = event.y - it.y * height
                }
                return draggedWidget != null
            }
            MotionEvent.ACTION_MOVE -> {
                draggedWidget?.let {
                    val idx = widgets.indexOf(it)
                    if (idx >= 0) {
                        val newX = ((event.x - dragOffsetX) / width).coerceIn(0f, 0.95f)
                        val newY = ((event.y - dragOffsetY) / height).coerceIn(0f, 0.95f)
                        widgets[idx] = it.copy(x = newX, y = newY)
                        draggedWidget = widgets[idx]
                        invalidate()
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                saveWidgets()
                draggedWidget = null
                return true
            }
        }
        return false
    }

    private fun findWidgetAt(x: Float, y: Float): StreamerWidget? {
        return widgets.lastOrNull { w ->
            if (!w.visible) return@lastOrNull false
            val px = w.x * width
            val py = w.y * height
            x >= px && x <= px + w.width && y >= py && y <= py + w.height
        }
    }
}
