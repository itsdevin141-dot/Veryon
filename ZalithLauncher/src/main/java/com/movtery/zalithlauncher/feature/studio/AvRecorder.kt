package com.movtery.zalithlauncher.feature.studio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AudioEffect
import android.media.audiofx.NoiseSuppressor
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Process
import android.view.Surface
import java.io.File
import java.nio.ByteBuffer

private const val RATE = 48000
private const val FRAMES = 1024

/** H.264 + AAC into MP4. Audio is the game sound, the microphone, both mixed, or nothing. */
class AvRecorder @SuppressLint("MissingPermission") constructor(
    file: File, width: Int, height: Int, fps: Int, bitrate: Int,
    projection: MediaProjection?, useMic: Boolean, noiseSuppression: Boolean
) {
    private class Sample(val track: Int, val data: ByteBuffer, val info: MediaCodec.BufferInfo)

    @Volatile var micMuted = false
    @Volatile private var running = true

    private var video: MediaCodec? = null
    private var audio: MediaCodec? = null
    private var muxer: MediaMuxer? = null
    private var game: AudioRecord? = null
    private var mic: AudioRecord? = null
    private val effects = ArrayList<AudioEffect>()
    private var videoThread: Thread? = null
    private var audioThread: Thread? = null

    private val tracks = if (projection != null || useMic) 2 else 1
    private var added = 0
    private var started = false
    private var written = 0
    private val muxerTracks = IntArray(2)
    private val pending = ArrayList<Sample>()

    lateinit var surface: Surface
        private set

    init {
        try {
            val vf = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            val v = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            video = v
            v.configure(vf, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            surface = v.createInputSurface()

            if (projection != null && Build.VERSION.SDK_INT >= 29) {
                val config = AudioPlaybackCaptureConfiguration.Builder(projection)
                    .addMatchingUid(Process.myUid())
                    .build()
                game = AudioRecord.Builder()
                    .setAudioFormat(format(AudioFormat.CHANNEL_IN_STEREO))
                    .setBufferSizeInBytes(FRAMES * 4 * 8)
                    .setAudioPlaybackCaptureConfig(config)
                    .build()
            }
            if (useMic) {
                val source = if (noiseSuppression) MediaRecorder.AudioSource.VOICE_COMMUNICATION
                else MediaRecorder.AudioSource.MIC
                val m = AudioRecord(source, RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, FRAMES * 2 * 8)
                mic = m
                check(m.state == AudioRecord.STATE_INITIALIZED) { "Microphone is busy" }
                if (noiseSuppression) {
                    if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(m.audioSessionId)?.let { effects.add(it) }
                    if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(m.audioSessionId)?.let { effects.add(it) }
                    effects.forEach { it.setEnabled(true) }
                }
            }
            if (tracks == 2) {
                val af = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, RATE, 2).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, 160_000)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, FRAMES * 4)
                }
                val a = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
                audio = a
                a.configure(af, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                a.start()
            }
            muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            v.start()
            game?.startRecording()
            mic?.startRecording()
            videoThread = Thread { drainVideo() }.apply { start() }
            if (tracks == 2) audioThread = Thread { pumpAudio() }.apply { start() }
        } catch (e: Exception) {
            release()
            throw e
        }
    }

    private fun format(channels: Int) = AudioFormat.Builder()
        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
        .setSampleRate(RATE)
        .setChannelMask(channels)
        .build()

    private fun drainVideo() {
        try {
            val info = MediaCodec.BufferInfo()
            var idle = 0
            while (true) {
                val end = drain(video!!, info, 0)
                if (end == true) break
                // give up if the encoder never delivers the end of stream
                if (!running && end == null && ++idle > 200) break
            }
        } catch (e: Exception) {
            android.util.Log.w("VeryonStudio", e)
        }
    }

    /** true = end of stream, false = got something, null = nothing ready. */
    private fun drain(codec: MediaCodec, info: MediaCodec.BufferInfo, slot: Int): Boolean? {
        val index = codec.dequeueOutputBuffer(info, 10_000)
        if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
            addTrack(slot, codec.outputFormat)
            return false
        }
        if (index < 0) return null
        if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
            val buffer = codec.getOutputBuffer(index)!!
            buffer.position(info.offset)
            buffer.limit(info.offset + info.size)
            write(slot, buffer, info)
        }
        codec.releaseOutputBuffer(index, false)
        return info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
    }

    @Synchronized
    private fun addTrack(slot: Int, format: MediaFormat) {
        muxerTracks[slot] = muxer!!.addTrack(format)
        if (++added == tracks) {
            muxer!!.start()
            started = true
            pending.forEach { put(it.track, it.data, it.info) }
            pending.clear()
        }
    }

    @Synchronized
    private fun write(slot: Int, data: ByteBuffer, info: MediaCodec.BufferInfo) {
        if (started) put(slot, data, info)
        else {
            val copy = ByteBuffer.allocate(info.size)
            copy.put(data)
            copy.flip()
            val i = MediaCodec.BufferInfo()
            i.set(0, info.size, info.presentationTimeUs, info.flags)
            pending.add(Sample(slot, copy, i))
        }
    }

    private fun put(slot: Int, data: ByteBuffer, info: MediaCodec.BufferInfo) {
        muxer!!.writeSampleData(muxerTracks[slot], data, info)
        written++
    }

    private fun pumpAudio() {
        try {
            val codec = audio!!
            val info = MediaCodec.BufferInfo()
            val gameData = ShortArray(FRAMES * 2)
            val micData = ShortArray(FRAMES)
            val mix = ShortArray(FRAMES * 2)
            var start = -1L
            var frames = 0L
            while (running) {
                mix.fill(0)
                game?.let { r ->
                    val n = r.read(gameData, 0, gameData.size)
                    for (i in 0 until n) mix[i] = gameData[i]
                }
                mic?.let { r ->
                    val n = r.read(micData, 0, micData.size)
                    if (!micMuted) for (i in 0 until n) for (c in 0..1) {
                        val k = i * 2 + c
                        mix[k] = (mix[k] + micData[i]).coerceIn(-32768, 32767).toShort()
                    }
                }
                if (start < 0) start = System.nanoTime() / 1000 - FRAMES * 1_000_000L / RATE
                val input = codec.dequeueInputBuffer(10_000)
                if (input >= 0) {
                    val buffer = codec.getInputBuffer(input)!!
                    buffer.clear()
                    buffer.order(java.nio.ByteOrder.nativeOrder()).asShortBuffer().put(mix)
                    codec.queueInputBuffer(input, 0, mix.size * 2, start + frames * 1_000_000L / RATE, 0)
                }
                frames += FRAMES
                while (drain(codec, info, 1) != null) Unit
            }
            var input = codec.dequeueInputBuffer(10_000)
            var tries = 0
            while (input < 0 && tries++ < 100) {
                drain(codec, info, 1)
                input = codec.dequeueInputBuffer(10_000)
            }
            if (input >= 0) codec.queueInputBuffer(input, 0, 0,
                start.coerceAtLeast(0) + frames * 1_000_000L / RATE, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            tries = 0
            while (drain(codec, info, 1) != true && tries++ < 200) Unit
        } catch (e: Exception) {
            android.util.Log.w("VeryonStudio", e)
        }
    }

    /** Call after the last frame has been drawn. Returns false if the file is unusable. */
    fun stop(): Boolean {
        running = false
        try { video?.signalEndOfInputStream() } catch (e: Exception) { android.util.Log.w("VeryonStudio", e) }
        videoThread?.join(5000)
        audioThread?.join(5000)
        val ok = try {
            if (started && written > 0) { muxer?.stop(); true } else false
        } catch (e: Exception) { false }
        release()
        return ok
    }

    private fun release() {
        running = false
        effects.forEach { it.release() }
        effects.clear()
        listOf(game, mic).forEach { r ->
            try { r?.stop() } catch (_: Exception) {}
            r?.release()
        }
        listOf(video, audio).forEach { c ->
            try { c?.stop() } catch (_: Exception) {}
            c?.release()
        }
        try { muxer?.release() } catch (_: Exception) {}
        game = null; mic = null; video = null; audio = null; muxer = null
    }
}
