package com.movtery.zalithlauncher.feature.streamer

import org.json.JSONArray
import org.json.JSONObject

data class StreamerWidget(
    val id: String,
    val type: WidgetType,
    val x: Float = 0.1f,
    val y: Float = 0.1f,
    val width: Int = 200,
    val height: Int = 100,
    val text: String = "",
    val imagePath: String = "",
    val textColor: Int = 0xFFFFFFFF.toInt(),
    val textSize: Float = 16f,
    val backgroundColor: Int = 0x80000000.toInt(),
    val visible: Boolean = true
) {
    enum class WidgetType { TEXT, IMAGE }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("type", type.name)
        put("x", x)
        put("y", y)
        put("width", width)
        put("height", height)
        put("text", text)
        put("imagePath", imagePath)
        put("textColor", textColor)
        put("textSize", textSize)
        put("backgroundColor", backgroundColor)
        put("visible", visible)
    }

    companion object {
        fun fromJson(obj: JSONObject) = StreamerWidget(
            id = obj.getString("id"),
            type = WidgetType.valueOf(obj.optString("type", "TEXT")),
            x = obj.optDouble("x", 0.1).toFloat(),
            y = obj.optDouble("y", 0.1).toFloat(),
            width = obj.optInt("width", 200),
            height = obj.optInt("height", 100),
            text = obj.optString("text", ""),
            imagePath = obj.optString("imagePath", ""),
            textColor = obj.optInt("textColor", 0xFFFFFFFF.toInt()),
            textSize = obj.optDouble("textSize", 16.0).toFloat(),
            backgroundColor = obj.optInt("backgroundColor", 0x80000000.toInt()),
            visible = obj.optBoolean("visible", true)
        )

        fun parseList(json: String): MutableList<StreamerWidget> {
            val result = mutableListOf<StreamerWidget>()
            try {
                val arr = JSONArray(json)
                for (i in 0 until arr.length()) {
                    result.add(fromJson(arr.getJSONObject(i)))
                }
            } catch (_: Exception) {}
            return result
        }

        fun toJsonString(list: List<StreamerWidget>): String {
            val arr = JSONArray()
            list.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }
    }
}
