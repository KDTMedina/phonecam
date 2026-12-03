package dev.phonecam.stream

import android.content.Context
import dev.phonecam.net.FrameSender
import dev.phonecam.protocol.EncodedFrame

/** Wires camera -> encoder -> network and owns their lifecycle. */
class StreamSession(
    private val context: Context,
    private val host: String,
    private val port: Int,
    private val settings: StreamSettings = StreamSettings(),
    private val onStopped: (Throwable?) -> Unit,
) {
    private var encoder: VideoEncoder? = null
    private var camera: CameraSource? = null
    private var sender: FrameSender? = null
    private var stopped = false

    // Only touched from the encoder callback thread.
    private var awaitingKeyFrame = false

    fun start() {
        val frameSender = FrameSender(host, port, settings) { error -> stop(error) }
        sender = frameSender

        val videoEncoder = VideoEncoder(settings, object : VideoEncoder.Listener {
            override fun onConfig(annexB: ByteArray) = frameSender.setConfig(annexB)

            override fun onFrame(frame: EncodedFrame) {
                if (awaitingKeyFrame && !frame.keyFrame) return
                if (frameSender.offer(frame)) {
                    awaitingKeyFrame = false
                } else {
                    // Network can't keep up: drop backlog, resume at the next key frame.
                    awaitingKeyFrame = true
                    frameSender.clear()
                    encoder?.requestKeyFrame()
                }
            }

            override fun onError(error: Throwable) = stop(error)
        })
        encoder = videoEncoder
        videoEncoder.start()

        frameSender.start()
        camera = CameraSource(context, settings, onFailure = { stop(it) }).also {
            it.open(videoEncoder.inputSurface)
        }
    }

    @Synchronized
    fun stop(error: Throwable? = null) {
        if (stopped) return
        stopped = true
        camera?.close()
        encoder?.stop()
        sender?.stop()
        onStopped(error)
    }
}
