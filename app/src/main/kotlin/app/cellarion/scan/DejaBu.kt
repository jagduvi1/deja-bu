package app.cellarion.scan

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import app.cellarion.scan.camera.CameraScreen
import app.cellarion.scan.connect.AskMissingScreen
import app.cellarion.scan.connect.ConnectScreen
import app.cellarion.scan.connect.ConnectState
import app.cellarion.scan.find.DescribeScreen
import app.cellarion.scan.find.NotFoundScreen
import app.cellarion.scan.find.TypeNameScreen
import app.cellarion.scan.find.WhichWineScreen
import app.cellarion.scan.settings.SettingsScreen
import app.cellarion.scan.wine.WineScreen

/** The whole app: one screen of [AppModel] at a time. */
@Composable
fun DejaBu(app: AppModel) {
    BackHandler(enabled = app.canGoBack, onBack = app::back)
    OpenBrowser(app)
    Surface {
        val screen = app.screen
        // Two screens of the same kind can follow each other. Each starts at the top.
        key(screen) {
            when (screen) {
                Screen.Opening -> Box(Modifier.fillMaxSize())
                Screen.Connect -> ConnectScreen(app.connect)
                Screen.AskMissing -> AskMissingScreen(app.connect, app.isRemoving, onRemove = app::removeConnection)
                Screen.Camera -> CameraScreen(app)
                is Screen.TypeName -> TypeNameScreen(screen, app.ask, onBack = app::back)
                is Screen.WhichWine -> WhichWineScreen(
                    screen.wines, app.ask, onNone = { app.noneOfThese(screen) }, onBack = app::back,
                )
                is Screen.NotFound -> NotFoundScreen(app, screen.hadCandidates)
                is Screen.Describe -> DescribeScreen(screen.form, app.ask, onBack = app::back)
                is Screen.OneWine -> WineScreen(app, screen.model)
                Screen.Settings -> SettingsScreen(app)
            }
        }
    }
}

/** Connecting can start on several screens, so the browser is opened here. A model cannot: it needs the activity. */
@Composable
private fun OpenBrowser(app: AppModel) {
    val state = app.connect.state
    val context = LocalContext.current
    LaunchedEffect(state) {
        if (state is ConnectState.OpenPage) app.connect.pageIsOpen(app.openPage(context, state.page))
    }
}
