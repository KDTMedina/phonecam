package dev.phonecam.net

import dev.phonecam.protocol.EncodedFrame
import dev.phonecam.protocol.Protocol
import dev.phonecam.stream.StreamSettings
import java.io.BufferedOutputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Sends frames over TCP on its own thread. The queue is bounded: when the network is
 * slower than the encoder, [offer] fails and the caller drops frames instead of letting
 * latency (and memory) grow without limit.
 */
class FrameSender(
    private val host: String,
    private val port: Int,
    private val settings: StreamSettings,
    private val onDisconnected: (Throwable?) -> Unit,
) {
    private val queue = ArrayBlockingQueue<EncodedFrame>(QUEUE_CAPACITY)

    @Volatile private var config: ByteArray? = null
    @Volatile private var running = false
    private var socket: Socket? = null
    private var thread: Thread? = null

    fun setConfig(annexB: ByteArray) {
        config = annexB
    }

    /** Returns false if the queue is full (caller should drop until the next key frame). */
    fun offer(frame: EncodedFrame): Boolean = queue.offer(frame)

    fun clear() = queue.clear()

    fun start() {
        running = true
        thread = Thread(::run, "sender").also { it.start() }
    }

    fun stop() {
        running = false
        runCatching { socket?.close() }
        thread?.interrupt()
        thread = null
    }

    private fun run() {
        var failure: Throwable? = null
        try {
            val s = Socket().apply {
                tcpNoDelay = true
                connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
            }
            socket = s
            val out = DataOutputStream(BufferedOutputStream(s.getOutputStream(), BUFFER_SIZE))
            Protocol.writePreamble(out)
            Protocol.writeHello(out, settings.width, settings.height, settings.fps)
            out.flush()

            var configSent = false
            while (running) {
                val frame = queue.poll(POLL_TIMEOUT_MS, TimeUnit.MILLISECONDS) ?: continue
                if (!configSent) {
                    val cfg = config ?: continue // no SPS/PPS yet; wait for it
                    Protocol.writeConfig(out, cfg)
                    configSent = true
                }
                Protocol.writeFrame(out, frame)
                out.flush()
            }
            Protocol.writeBye(out)
            out.flush()
        } catch (e: InterruptedException) {
            // normal shutdown
        } catch (e: Exception) {
            if (running) failure = e
        } finally {
            runCatching { socket?.close() }
            if (running) onDisconnected(failure)
        }
    }

    private companion object {
        const val QUEUE_CAPACITY = 15 // ~0.5 s at 30 fps
        const val CONNECT_TIMEOUT_MS = 5_000
        const val POLL_TIMEOUT_MS = 200L
        const val BUFFER_SIZE = 64 * 1024
    }
}
