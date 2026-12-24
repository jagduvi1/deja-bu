package app.cellarion.scan

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import app.cellarion.scan.ui.DejaBuTheme

/** The only activity. Which screen it shows is decided in [AppModel]. */
class MainActivity : ComponentActivity() {
    private val app: AppModel by viewModels { AppModel.Factory }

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
        val isVolume = keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
        if (!isVolume || app.screen != Screen.Camera) return super.onKeyDown(keyCode, event)
        if (event.repeatCount == 0) app.camera.takePhoto()
        return true
    }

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
