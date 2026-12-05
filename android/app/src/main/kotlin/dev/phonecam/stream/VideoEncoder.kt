package dev.phonecam.stream

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Surface
import dev.phonecam.protocol.EncodedFrame

/**
 * Hardware H.264 encoder fed through an input [Surface], so camera frames reach the
 * encoder without any CPU copy or colour conversion (the main lever for low heat).
 *
 * Some phones reject strict settings (CBR, explicit profile), so [start] tries
 * progressively more compatible configurations until one is accepted.
 */
class VideoEncoder(
  private val settings: StreamSettings,
  private val listener: Listener,
) {
  interface Listener {
    fun onConfig(annexB: ByteArray)
    fun onFrame(frame: EncodedFrame)
    fun onError(error: Throwable)
  }

  private enum class Attempt { CBR_BASELINE, VBR_BASELINE, MINIMAL }

  private var codec: MediaCodec? = null
  private var thread: HandlerThread? = null

  /** Valid after [start]. Hand this to the camera as a capture target. */
  lateinit var inputSurface: Surface
    private set

  fun start() {
    val handlerThread = HandlerThread("encoder").also { it.start() }
    thread = handlerThread
    val handler = Handler(handlerThread.looper)

    var lastError: Exception? = null
    for (attempt in Attempt.values()) {
      var encoder: MediaCodec? = null
      try {
        encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        encoder.setCallback(callback, handler)
        encoder.configure(buildFormat(attempt), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        inputSurface = encoder.createInputSurface()
        encoder.start()
        codec = encoder
        Log.i(TAG, "Encoder started with $attempt")
        return
      } catch (e: Exception) {
        Log.w(TAG, "Encoder attempt $attempt failed: ${e.message}")
        lastError = e
        runCatching { encoder?.release() }
      }
    }
    throw IllegalStateException("Encoder not supported: ${lastError?.message}", lastError)
  }

  private fun buildFormat(attempt: Attempt): MediaFormat =
    MediaFormat.createVideoFormat(
      MediaFormat.MIMETYPE_VIDEO_AVC, settings.width, settings.height,
    ).apply {
      setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
      setInteger(MediaFormat.KEY_BIT_RATE, settings.bitrate)
      setInteger(MediaFormat.KEY_FRAME_RATE, settings.fps)
      setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, settings.keyFrameIntervalSeconds)
      if (attempt != Attempt.MINIMAL) {
        // Baseline profile: no B-frames, so decode order == display order (low latency).
        setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline)
        val mode = if (attempt == Attempt.CBR_BASELINE) {
          MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR
        } else {
          MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR
        }
        setInteger(MediaFormat.KEY_BITRATE_MODE, mode)
      }
      if (attempt == Attempt.CBR_BASELINE) {
        setInteger(MediaFormat.KEY_PRIORITY, 0) // real-time
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
          setInteger(MediaFormat.KEY_LATENCY, 1)
        }
      }
    }

  /** Ask the encoder for an immediate key frame (used to recover after dropped frames). */
  fun requestKeyFrame() {
    runCatching {
      codec?.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0) })
    }
  }

  fun stop() {
    runCatching { codec?.stop() }
    runCatching { codec?.release() }
    codec = null
    runCatching { inputSurface.release() }
    thread?.quitSafely()
    thread = null
  }

  private val callback = object : MediaCodec.Callback() {
    override fun onInputBufferAvailable(codec: MediaCodec, index: Int) = Unit // surface input

    override fun onOutputBufferAvailable(codec: MediaCodec, index: Int, info: MediaCodec.BufferInfo) {
      try {
        val buffer = codec.getOutputBuffer(index)
        if (buffer != null && info.size > 0) {
          val bytes = ByteArray(info.size)
          buffer.position(info.offset)
          buffer.limit(info.offset + info.size)
          buffer.get(bytes)
          if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
            listener.onConfig(bytes)
          } else {
            val key = info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0
            listener.onFrame(EncodedFrame(bytes, info.presentationTimeUs, key))
          }
        }
      } finally {
        codec.releaseOutputBuffer(index, false)
      }
    }

    override fun onError(codec: MediaCodec, e: MediaCodec.CodecException) = listener.onError(e)

    override fun onOutputFormatChanged(codec: MediaCodec, format: MediaFormat) = Unit
  }

  private companion object {
    const val TAG = "VideoEncoder"
  }
}
