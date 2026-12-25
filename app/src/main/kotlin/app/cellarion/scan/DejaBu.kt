package app.cellarion.scan

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import app.cellarion.scan.camera.CameraScreen
import app.cellarion.scan.connect.AskMissingScreen
import app.cellarion.scan.connect.ConnectScreen
import app.cellarion.scan.connect.ConnectState
import app.cellarion.scan.connect.OwnServerScreen
import app.cellarion.scan.connect.rememberSignInTab
import app.cellarion.scan.find.DescribeScreen
import app.cellarion.scan.find.NotFoundScreen
import app.cellarion.scan.ai.OwnAiScreen
import app.cellarion.scan.find.TypeNameScreen
import app.cellarion.scan.find.WhichWineScreen
import app.cellarion.scan.settings.SettingsScreen
import app.cellarion.scan.ui.LocalServers
import app.cellarion.scan.wine.WineScreen

/** The whole app: one screen of [AppModel] at a time. */
@Composable
fun DejaBu(app: AppModel) {
    BackHandler(enabled = app.canGoBack, onBack = app::back)
    OpenBrowser(app)
    CompositionLocalProvider(LocalServers provides app.servers) {
        Surface {
            val screen = app.screen
            // Two screens of the same kind can follow each other. Each starts at the top.
            key(screen) { Shown(app, screen) }
        }
    }
}

@Composable
private fun Shown(app: AppModel, screen: Screen) = when (screen) {
    Screen.Opening -> Box(Modifier.fillMaxSize())
    Screen.Connect -> ConnectScreen(app)
    is Screen.OwnServer -> OwnServerScreen(app, screen.form)
    Screen.AskMissing -> AskMissingScreen(app)
    Screen.Camera -> CameraScreen(app)
    is Screen.TypeName -> TypeNameScreen(screen, app.ask, onBack = app::back)
    is Screen.WhichWine -> WhichWineScreen(
        app, screen.wines, onNone = { app.noneOfThese(screen.asked) },
    )
    is Screen.NotFound -> NotFoundScreen(app, screen.hadCandidates, screen.aiTrouble)
    is Screen.Describe -> DescribeScreen(app, screen.form)
    is Screen.OneWine -> WineScreen(app, screen.model, screen.doubt)
    is Screen.PhotoToSend -> CameraScreen(app, isToSend = true)
    Screen.Settings -> SettingsScreen(app)
    is Screen.OwnAi -> OwnAiScreen(screen.model, onBack = app::back)
}

/** Connecting can start on several screens, so the browser is opened here. A model cannot: it needs the activity. */
@Composable
private fun OpenBrowser(app: AppModel) {
    val state = app.connect.state
    val tab = rememberSignInTab(app.connect)
    LaunchedEffect(state) {
        if (state is ConnectState.OpenPage) app.connect.pageIsOpen(app.openPage(tab, state))
    }
}
