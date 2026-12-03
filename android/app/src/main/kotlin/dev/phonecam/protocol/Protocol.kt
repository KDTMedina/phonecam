package dev.phonecam.protocol

import java.io.DataOutputStream

/** Wire protocol v1. See docs/PROTOCOL.md. */
object Protocol {
    private val MAGIC = byteArrayOf('P'.code.toByte(), 'C'.code.toByte(), 'A'.code.toByte(), 'M'.code.toByte())
    private const val VERSION = 1

    private const val MSG_HELLO = 0x01
    private const val MSG_CONFIG = 0x02
    private const val MSG_FRAME = 0x03
    private const val MSG_BYE = 0x04

    private const val CODEC_H264 = 0x01
    private const val FLAG_KEYFRAME = 0x01

    fun writePreamble(out: DataOutputStream) {
        out.write(MAGIC)
        out.writeByte(VERSION)
    }

    fun writeHello(out: DataOutputStream, width: Int, height: Int, fps: Int) {
        writeHeader(out, MSG_HELLO, 6)
        out.writeShort(width)
        out.writeShort(height)
        out.writeByte(fps)
        out.writeByte(CODEC_H264)
    }

    fun writeConfig(out: DataOutputStream, annexB: ByteArray) {
        writeHeader(out, MSG_CONFIG, annexB.size)
        out.write(annexB)
    }

    fun writeFrame(out: DataOutputStream, frame: EncodedFrame) {
        writeHeader(out, MSG_FRAME, 9 + frame.data.size)
        out.writeLong(frame.ptsUs)
        out.writeByte(if (frame.keyFrame) FLAG_KEYFRAME else 0)
        out.write(frame.data)
    }

    fun writeBye(out: DataOutputStream) = writeHeader(out, MSG_BYE, 0)

    private fun writeHeader(out: DataOutputStream, type: Int, length: Int) {
        out.writeByte(type)
        out.writeInt(length)
    }
}

/** One encoded H.264 access unit in Annex-B format. */
class EncodedFrame(
    val data: ByteArray,
    val ptsUs: Long,
    val keyFrame: Boolean,
)
