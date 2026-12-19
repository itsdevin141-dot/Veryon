package com.movtery.zalithlauncher.feature.studio

import android.app.Activity
import android.content.Intent
import android.media.MediaPlayer
import android.widget.Toast
import com.movtery.zalithlauncher.utils.path.PathManager
import java.io.File

/** Plays the .mp3 files the user puts in the "songs" folder. */
object SongPlayer {
    private var player: MediaPlayer? = null
    private var current: File? = null

    fun folder() = File(PathManager.DIR_GAME_HOME, "songs").apply { mkdirs() }

    private fun songs(): List<File> = folder()
        .listFiles { f -> f.isFile && f.extension.equals("mp3", true) }
        ?.sortedBy { it.name.lowercase() } ?: emptyList()

    fun show(a: Activity) {
        val list = songs()
        val controls = listOf(
            if (player?.isPlaying == true) "Pause" else "Play",
            "Next", "Previous", "Stop", "Import MP3"
        )
        val labels = controls + list.map { it.nameWithoutExtension }
        val selected = list.indexOf(current).let { if (it < 0) -1 else it + controls.size }
        val title = if (list.isEmpty()) "Song player\nAdd .mp3 files to:\n${folder().absolutePath}" else "Song player"
        VeryonGlass.show(a, title, labels, selected) { i ->
            val now = list.indexOf(current)
            when {
                i == 3 -> release()
                i == 4 -> {
                    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "audio/*"
                    }
                    a.startActivityForResult(intent, REQUEST_IMPORT_MP3)
                }
                list.isEmpty() -> Unit
                i == 0 -> {
                    val p = player
                    if (p == null) play(a, list, 0) else if (p.isPlaying) p.pause() else p.start()
                }
                i == 1 -> play(a, list, (now + 1) % list.size)
                i == 2 -> play(a, list, (if (now <= 0) list.size else now) - 1)
                else -> play(a, list, i - controls.size)
            }
            show(a)
        }
    }

    private const val REQUEST_IMPORT_MP3 = 7412

    @JvmStatic
    fun onActivityResult(a: Activity, requestCode: Int, resultCode: Int, data: Intent?): Boolean {
        if (requestCode != REQUEST_IMPORT_MP3) return false
        if (resultCode == Activity.RESULT_OK) {
            val uri = data?.data ?: return true
            runCatching {
                val name = a.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
                } ?: "Imported_${System.currentTimeMillis()}.mp3"
                val safeName = name.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._ -]"), "_")
                val target = File(folder(), if (safeName.endsWith(".mp3", true)) safeName else "$safeName.mp3")
                a.contentResolver.openInputStream(uri)?.use { input -> target.outputStream().use { input.copyTo(it) } }
                    ?: error("Unable to read selected audio")
                Toast.makeText(a, "Imported ${target.name}", Toast.LENGTH_SHORT).show()
                show(a)
            }.onFailure { Toast.makeText(a, "MP3 import failed: ${it.message}", Toast.LENGTH_LONG).show() }
        }
        return true
    }

    private fun play(a: Activity, list: List<File>, index: Int) {
        release()
        val app = a.applicationContext
        try {
            player = MediaPlayer().apply {
                setDataSource(list[index].absolutePath)
                prepare()
                setOnCompletionListener { play(a, list, (index + 1) % list.size) }
                start()
            }
            current = list[index]
        } catch (e: Exception) {
            release()
            Toast.makeText(app, "Cannot play this file", Toast.LENGTH_SHORT).show()
        }
    }

    private fun release() {
        player?.release()
        player = null
        current = null
    }
}
