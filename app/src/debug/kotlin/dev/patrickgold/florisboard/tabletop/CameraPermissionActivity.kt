package dev.patrickgold.florisboard.tabletop

import android.Manifest
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider

class PracticeProvider : FileProvider()

class CameraPermissionActivity : ComponentActivity() {
    private val request = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val message = if (granted) "Reopen Tabletop to start the camera."
            else "Enable Camera in Android Settings → Apps → Dictate Keyboard → Permissions."
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) request.launch(Manifest.permission.CAMERA)
    }
}
