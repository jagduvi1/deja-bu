package app.cellarion.scan

import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.DEFAULT_ARGS_KEY
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.cellarion.addon.Failure
import app.cellarion.addon.KnownWine
import app.cellarion.addon.Label
import app.cellarion.addon.NewWine
import app.cellarion.addon.Reply
import app.cellarion.addon.Right
import app.cellarion.addon.WineCheck
import app.cellarion.addon.WineQuestion
import app.cellarion.scan.camera.CameraModel
import app.cellarion.scan.connect.ConnectMessage
import app.cellarion.scan.connect.ConnectModel
import app.cellarion.scan.connect.OwnServerForm
import app.cellarion.scan.find.AskModel
import app.cellarion.scan.find.DescribeForm
import app.cellarion.scan.wine.ShownWine
import app.cellarion.scan.wine.WineModel
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Decides which screen is shown. The way to a wine is: camera, then perhaps "Which one is it?", then the wine. Each
 * screen has its own small model; what they find out comes together here.
 */
class AppModel(parts: AppParts, saved: SavedStateHandle) : ViewModel() {
    /** The screens on top of each other. The last one is shown, and Back takes it away. */
    private var screens by mutableStateOf(listOf<Screen>(Screen.Opening))
    val screen: Screen get() = screens.last()

    /** True while Cellarion is being told that the connection is over. */
    var isRemoving by mutableStateOf(false)
        private set

    val servers = parts.servers
    val openPage = parts.openPage
    val cameraPicture = parts.cameraPicture

    private val api = WatchedApi({ servers.current.api }, ::failed)
    private val unfinished = Unfinished(saved)
    private var inHand = InHand()

    val pictures = Pictures(api)
    val account = Account({ servers.current.keys }, { servers.current.remembered })
    val connect = ConnectModel(servers, viewModelScope, onConnected = ::connected)
    val ask = AskModel(api, { servers.current.hasNetwork }, viewModelScope, onAnswer = ::answered)
    val camera = CameraModel(parts.labelReader, ask, viewModelScope)

    init {
        viewModelScope.launch {
            servers.open()
            if (account.open()) {
                showFirstScreen()
                // This deletes an attempt to change the rights that nobody finished.
                servers.current.connection.isWaiting()
                updateAccount()
            } else {
                show(Screen.Connect)
                connect.lookForOpenAttempt()
            }
        }
    }

    // ---- Moving between the screens

    val canGoBack: Boolean get() = screens.size > 1 || isWaitingAtCamera
    private val isWaitingAtCamera get() = screen == Screen.Camera && camera.isBusy

    /** For a member who waits at the camera, Back stops what they wait for. The next one leaves. */
    fun back() {
        if (isWaitingAtCamera) {
            camera.stopReading()
            return ask.cancel()
        }
        if (canGoBack) go(screens.dropLast(1))
        if (screen == Screen.Camera) pointAt(InHand())
    }

    fun typeName() = open(Screen.TypeName())

    fun openSettings() = open(Screen.Settings)

    /** The form for the member's own server, with the one in use. */
    fun askForServer() = open(Screen.OwnServer(OwnServerForm(servers.current.server.takeIf { servers.isOwn })))

    /** Another photo of the bottle in hand. The lines that were read before go along with the new ones. */
    fun photoOfTheSame() {
        show(Screen.Camera)
        pointAt(inHand)
    }

    fun describe() = open(Screen.Describe(DescribeForm(inHand.lines)))

    /** Back to the description the member gave, to say more about the wine. */
    fun describeMore() = go(screens.dropLastWhile { it !is Screen.Describe })

    private fun open(next: Screen) = go(screens + next)

    private fun show(only: Screen) = go(listOf(only))

    private fun go(to: List<Screen>) {
        ask.cancel()
        camera.leave()
        connect.leave()
        screens = to
        unfinished.wine = (screen as? Screen.OneWine)?.model?.wine?.id
    }

    private fun pointAt(bottle: InHand) {
        inHand = bottle
        camera.start(bottle.lines)
    }

    // ---- Finding the wine

    fun notThisWine(shown: ShownWine) {
        val others = (shown as? ShownWine.Known)?.check?.others.orEmpty()
        when {
            screens.getOrNull(screens.size - 2) is Screen.WhichWine -> back()
            others.isEmpty() -> open(Screen.NotFound(hadCandidates = true))
            else -> open(Screen.WhichWine(others, asked = null))
        }
    }

    fun noneOfThese(list: Screen.WhichWine) {
        val asked = list.asked
        if (asked is NewWine) ask.ask(asked.copy(noneOfTheCandidates = true))
        else open(Screen.NotFound(hadCandidates = true))
    }

    private fun answered(question: WineQuestion, check: WineCheck) {
        if (question is Label) inHand = InHand(question.lines, check.read?.vintage)
        when (check) {
            is WineCheck.Sure -> openWine(ShownWine.Known(check))
            is WineCheck.NotSure -> open(Screen.WhichWine(check.candidates, question))
            is WineCheck.NotKnown -> when {
                question is NewWine -> openWine(ShownWine.New(question, check.fit))
                question is Label && question.lines.isEmpty() -> camera.barcodeIsUnknown(question.barcode)
                else -> open(Screen.NotFound(hadCandidates = false))
            }
        }
    }

    private fun openWine(wine: ShownWine) {
        val model = WineModel(wine, inHand.year, api, account, unfinished, viewModelScope) { wines, asked ->
            open(Screen.WhichWine(wines, asked))
        }
        open(Screen.OneWine(model))
    }

    // ---- The connection

    /** [keepServer]: the member wants to connect to their own server again, and not type its address once more. */
    fun removeConnection(keepServer: Boolean) {
        if (isRemoving) return
        isRemoving = true
        viewModelScope.launch {
            // To the end, also when the member closes the app: half of it would leave something of theirs behind.
            val told = withContext(NonCancellable) {
                servers.current.connection.remove().also {
                    account.forget()
                    if (!keepServer) servers.useUsual()
                }
            }
            isRemoving = false
            disconnected(if (told) ConnectMessage.REMOVED else ConnectMessage.REMOVED_ONLY_HERE)
        }
    }

    fun useUsualServer() {
        viewModelScope.launch {
            servers.useUsual()
            show(Screen.Connect)
        }
    }

    private suspend fun connected() {
        account.open()
        // On the other screens the member only changed what the app may do, and goes on where they were.
        if (screens.first() != Screen.Camera) showFirstScreen()
        updateAccount()
    }

    /** The wine that was on the screen when Android closed the app is asked about again. */
    private fun showFirstScreen() {
        if (Right.WINE_MATCH !in account.rights) return show(Screen.AskMissing)
        // Read them first: showing the camera forgets them.
        val wine = unfinished.wine
        val year = unfinished.year
        show(Screen.Camera)
        pointAt(InHand(year = year))
        if (wine != null) ask.ask(KnownWine(wine))
    }

    private suspend fun updateAccount() {
        (api.me() as? Reply.Ok)?.let { account.update(it.value) }
        val isSaid = screen == Screen.Connect || screen == Screen.AskMissing
        if (Right.WINE_MATCH !in account.rights && !isSaid) show(Screen.AskMissing)
    }

    private fun failed(why: Failure) {
        when (why) {
            Failure.ConnectionEnded -> viewModelScope.launch {
                account.forget()
                disconnected(ConnectMessage.ENDED)
            }
            is Failure.RightMissing -> {
                account.lost(why.right)
                if (why.right == Right.WINE_MATCH) show(Screen.AskMissing)
            }
            else -> Unit
        }
    }

    private fun disconnected(message: ConnectMessage) {
        inHand = InHand()
        show(Screen.Connect)
        connect.say(message)
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { AppModel((this[APPLICATION_KEY] as DejaBuApp).parts, savedByAndroid()) }
        }

        /**
         * Only what Android saved for this app. By itself it would begin with what stands in the intent that started
         * the app, and any app can send one: it could name a wine to ask about.
         */
        private fun CreationExtras.savedByAndroid(): SavedStateHandle =
            MutableCreationExtras(this).apply { this[DEFAULT_ARGS_KEY] = Bundle() }.createSavedStateHandle()
    }
}
