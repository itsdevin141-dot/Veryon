package com.movtery.zalithlauncher.ui.view

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.util.AttributeSet
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.movtery.zalithlauncher.setting.AllSettings
import java.io.File

class VideoBackgroundView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : SurfaceView(context, attrs), SurfaceHolder.Callback {

    private var mediaPlayer: MediaPlayer? = null
    private var videoPath: String = ""
    private var surfaceReady = false

    init {
        holder.addCallback(this)
    }

    fun loadBackground() {
        val type = AllSettings.customBackgroundType.getValue()
        val path = AllSettings.customBackgroundPath.getValue()
        if (type == "video" && path.isNotEmpty() && File(path).exists()) {
            videoPath = path
            if (surfaceReady) startVideo()
        }
    }

    private fun startVideo() {
        try {
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply {
                setDataSource(videoPath)
                setSurface(holder.surface)
                isLooping = true
                setVolume(0f, 0f) // mute
                prepare()
                start()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun release() {
        mediaPlayer?.release()
        mediaPlayer = null
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        surfaceReady = true
        if (videoPath.isNotEmpty()) startVideo()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surfaceReady = false
        mediaPlayer?.pause()
    }
}
