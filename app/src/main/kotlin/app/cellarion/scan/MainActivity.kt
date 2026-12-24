package app.cellarion.scan

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import app.cellarion.scan.camera.CameraStatus
import app.cellarion.scan.camera.mayUseCamera
import app.cellarion.scan.ui.DejaBuTheme

/** The only activity. Which screen it shows is decided in [AppModel]. */
class MainActivity : ComponentActivity() {
    private val app: AppModel by viewModels { AppModel.Factory }

    /** The volume key that took a photo, until another key goes down. */
    private var shutter: Int? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && isOnTopOfAnother()) return handOver()
        enableEdgeToEdge()
        if (savedInstanceState == null) takeAnswer(intent)
        setContent { DejaBuTheme { DejaBu(app) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeAnswer(intent)
    }

    /** Android calls onNewIntent before this. So when no answer is here now, the member came back without one. */
    override fun onResume() {
        super.onResume()
        app.connect.backWithoutAnswer()
    }

    /** The volume keys take the photo: they are easy to find with a bottle in the other hand. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (event.repeatCount == 0) {
            val isVolume = keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
            shutter = keyCode.takeIf { isVolume && isCameraOn() }
            if (shutter != null) app.takePhoto()
        }
        return keyCode == shutter || super.onKeyDown(keyCode, event)
    }

    /** Android makes a sound when a volume key comes up again, so the app takes that as well. */
    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        keyCode == shutter || super.onKeyUp(keyCode, event)

    /** Without a picture there is no photo to take, and the volume keys do what they always do. */
    private fun isCameraOn() = (app.screen == Screen.Camera || app.screen is Screen.PhotoToSend) &&
        mayUseCamera() && app.camera.status.value == CameraStatus.WORKS

    /**
     * Some browsers put a second copy of this activity on top of their tab when they come back. The first one is still
     * there and waits for the answer. An intent that clears what is on top has found no other copy.
     */
    private fun isOnTopOfAnother() =
        intent.data != null && !isTaskRoot && intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP == 0

    /** The first copy comes to the front with the answer. This one goes, and so does the browser's tab. */
    private fun handOver() {
        val toTheFirst = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        startActivity(Intent(this, MainActivity::class.java).setData(intent.data).setFlags(toTheFirst))
        finish()
    }

    /** Android opens the app with the return address, when the browser was sent there. */
    private fun takeAnswer(intent: Intent) {
        intent.data?.let { app.connect.backWith(it.toString()) }
    }
}
