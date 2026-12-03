package dev.phonecam.stream

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.os.Handler
import android.os.HandlerThread
import android.util.Range
import android.view.Surface

/** Opens a camera and streams its frames directly into [target] (the encoder's surface). */
class CameraSource(
    context: Context,
    private val settings: StreamSettings,
    private val lensFacing: Int = CameraCharacteristics.LENS_FACING_BACK,
    private val onFailure: (Throwable) -> Unit,
) {
    private val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private var thread: HandlerThread? = null
    private var device: CameraDevice? = null
    private var session: CameraCaptureSession? = null

    @SuppressLint("MissingPermission") // permission is requested by MainActivity before start()
    fun open(target: Surface) {
        val handlerThread = HandlerThread("camera").also { it.start() }
        thread = handlerThread
        val handler = Handler(handlerThread.looper)

        val cameraId = findCamera() ?: return onFailure(IllegalStateException("No matching camera"))

        manager.openCamera(
            cameraId,
            object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    device = camera
                    createSession(camera, target, handler, cameraId)
                }

                override fun onDisconnected(camera: CameraDevice) = close()

                override fun onError(camera: CameraDevice, error: Int) {
                    close()
                    onFailure(IllegalStateException("Camera error $error"))
                }
            },
            handler,
        )
    }

    fun close() {
        runCatching { session?.close() }
        runCatching { device?.close() }
        session = null
        device = null
        thread?.quitSafely()
        thread = null
    }

    private fun findCamera(): String? = manager.cameraIdList.firstOrNull { id ->
        manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == lensFacing
    }

    @Suppress("DEPRECATION") // list-based API works on every supported API level
    private fun createSession(camera: CameraDevice, target: Surface, handler: Handler, cameraId: String) {
        try {
            camera.createCaptureSession(
                listOf(target),
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(captured: CameraCaptureSession) {
                        session = captured
                        val request = camera.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                            addTarget(target)
                            chooseFpsRange(cameraId)?.let { set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it) }
                        }
                        captured.setRepeatingRequest(request.build(), null, handler)
                    }

                    override fun onConfigureFailed(captured: CameraCaptureSession) {
                        onFailure(IllegalStateException("Camera session configuration failed"))
                    }
                },
                handler,
            )
        } catch (e: CameraAccessException) {
            onFailure(e)
        }
    }

    /** Lock the frame rate to a steady value; variable fps wastes power and jitters the stream. */
    private fun chooseFpsRange(cameraId: String): Range<Int>? {
        val ranges = manager.getCameraCharacteristics(cameraId)
            .get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES) ?: return null
        return ranges.firstOrNull { it.lower == settings.fps && it.upper == settings.fps }
            ?: ranges.filter { it.upper == settings.fps }.maxByOrNull { it.lower }
    }
}
