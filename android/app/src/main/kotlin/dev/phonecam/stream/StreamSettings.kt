package dev.phonecam.stream

/** Video parameters. 720p30 at 4 Mbps is a good balance of quality, latency and heat. */
data class StreamSettings(
    val width: Int = 1280,
    val height: Int = 720,
    val fps: Int = 30,
    val bitrate: Int = 4_000_000,
    val keyFrameIntervalSeconds: Int = 1,
)
