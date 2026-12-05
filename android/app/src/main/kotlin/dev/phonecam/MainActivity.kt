package dev.phonecam

import android.Manifest
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import dev.phonecam.stream.StreamSession

/**
 * Minimal control screen. There is deliberately no camera preview: rendering one costs
 * GPU/screen power and heat, and the PC shows the real picture.
 */
class MainActivity : ComponentActivity() {
    private lateinit var hostInput: EditText
    private lateinit var portInput: EditText
    private lateinit var toggle: Button
    private lateinit var status: TextView
    private var session: StreamSession? = null

    private val cameraPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startStreaming() else setStatus("Camera permission denied")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(buildUi())
    }

    override fun onDestroy() {
        session?.stop()
        super.onDestroy()
    }

    private fun buildUi(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(48, 48, 48, 48)

        hostInput = EditText(context).apply {
            hint = "PC address (127.0.0.1 for USB)"
            setText("127.0.0.1")
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        }
        portInput = EditText(context).apply {
            hint = "Port"
            setText("5000")
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        toggle = Button(context).apply {
            text = "Start"
            setOnClickListener { onToggle() }
        }
        status = TextView(context).apply { text = "Idle" }

        listOf(hostInput, portInput, toggle, status).forEach { addView(it) }
    }

    private fun onToggle() {
        if (session != null) stopStreaming() else cameraPermission.launch(Manifest.permission.CAMERA)
    }

    private fun startStreaming() {
        val host = hostInput.text.toString().trim()
        val port = portInput.text.toString().toIntOrNull()
        if (host.isEmpty() || port == null || port !in 1..65535) {
            setStatus("Enter a valid address and port")
            return
        }
      val newSession = StreamSession(this, host, port) { error ->
        runOnUiThread {
          session = null
          toggle.text = "Start"
          setStatus(if (error == null) "Stopped" else "Stopped: ${error.message}")
        }
      }
      session = newSession
      toggle.text = "Stop"
      setStatus("Connecting to $host:$port...")
      try {
        newSession.start()
      } catch (e: Exception) {
        newSession.stop(e)
      }
    }

    private fun stopStreaming() {
        session?.stop()
    }

    private fun setStatus(text: String) {
        status.text = text
    }
}
