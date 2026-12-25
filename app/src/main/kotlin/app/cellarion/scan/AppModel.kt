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
import app.cellarion.addon.Wine
import app.cellarion.addon.WineCheck
import app.cellarion.addon.WineQuestion
import app.cellarion.ai.AiTrouble
import app.cellarion.ai.AiUse
import app.cellarion.ai.LabelFacts
import app.cellarion.ai.plus
import app.cellarion.scan.ai.Ai
import app.cellarion.scan.ai.AiNotes
import app.cellarion.scan.ai.FirstLook
import app.cellarion.scan.ai.OwnAiModel
import app.cellarion.scan.ai.SecondLook
import app.cellarion.scan.ai.Seen
import app.cellarion.scan.ai.isAbout
import app.cellarion.scan.camera.CameraModel
import app.cellarion.scan.connect.ConnectMessage
import app.cellarion.scan.connect.ConnectModel
import app.cellarion.scan.connect.OwnServerForm
import app.cellarion.scan.find.AskModel
import app.cellarion.scan.find.DescribeForm
import app.cellarion.scan.wine.ShownWine
import app.cellarion.scan.wine.TellModel
import app.cellarion.scan.wine.WineModel
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Decides which screen is shown. The way to a wine is: camera, then the wine, also when Cellarion is not sure which one
 * it is. Each screen has its own small model; what they find out comes together here.
 */
class AppModel(parts: AppParts, saved: SavedStateHandle) : ViewModel() {
    /** The screens on top of each other. The last one is shown, and Back takes it away. */
    private var steps by mutableStateOf(listOf(Step(Screen.Opening)))
    val screen: Screen get() = steps.last().screen
    private val inHand: InHand get() = steps.last().inHand

    /** What the member's AI took for the bottle on this screen: reading its label, and looking it up on the web. */
    val aiUse: AiUse? get() = inHand.aiUse + (screen as? Screen.OneWine)?.model?.notes?.use

    /** True while Cellarion is being told that the connection is over. */
    var isRemoving by mutableStateOf(false)
        private set

    val servers = parts.servers
    val openPage = parts.openPage
    val cameraPicture = parts.cameraPicture

    private val api = WatchedApi({ servers.current.api }, ::failed)
    private val unfinished = Unfinished(saved)

    val pictures = Pictures(api)
    val account = Account({ servers.current.keys }, { servers.current.remembered })
    val connect = ConnectModel(servers, viewModelScope, onConnected = ::connected)
    val ask = AskModel(api, { servers.current.hasNetwork }, viewModelScope, ::guessFailed, ::answered)
    val ai = Ai(parts.ai)
    val look = SecondLook(ai, api, viewModelScope, onDone = ::lookedTwice)
    val camera = CameraModel(parts.labelReader, ask, look, viewModelScope)

    /** Cellarion was not sure, and is asked about the likeliest of these wines. */
    private var guess: Guess? = null

    private class Guess(val likeliest: Wine, val doubt: Doubt, val bottle: InHand)

    /** The last ones. Going back to a wine must not search the web for it again. */
    private var notes: AiNotes? = null

    init {
        viewModelScope.launch {
            servers.open()
            ai.load()
            if (account.open()) {
                ai.goesOnWith(account.remembered?.id)
                showFirstScreen()
                // This deletes an attempt to change the rights that nobody finished.
                servers.current.connection.isWaiting()
                updateAccount()
            } else {
                ai.waits()
                show(Screen.Connect)
                connect.lookForOpenAttempt()
            }
        }
    }

    // ---- Moving between the screens

    /** False on the first screen: there is no other one to go back to. */
    val hasScreenBelow: Boolean get() = steps.size > 1

    /** When this is false, Android takes Back and leaves the app. */
    val canGoBack: Boolean get() = hasScreenBelow || (screen == Screen.Camera && camera.isBusy)

    /**
     * To the screen below, also while the member waits for an answer. The first camera has none below. There Back only
     * stops what the member waits for, and the next one leaves the app.
     */
    fun back() {
        if (hasScreenBelow) return go(steps.dropLast(1))
        camera.stopReading()
        ask.cancel()
        look.cancel()
    }

    fun typeName() = open(Screen.TypeName())

    fun openSettings() = open(Screen.Settings)

    fun openOwnAi() = open(Screen.OwnAi(OwnAiModel(ai, viewModelScope)))

    /** From the first screen. Nobody is connected there, so nothing else can be done with the key. */
    fun removeKeptKey() {
        viewModelScope.launch { ai.forget() }
    }

    /** The form for the member's own server, with the one in use. */
    fun askForServer() = open(Screen.OwnServer(OwnServerForm(servers.current.server.takeIf { servers.isOwn })))

    /** Another photo of the bottle in hand. What was read or typed before goes along with the new lines. */
    fun photoOfTheSame() = open(Screen.Camera)

    /** A photo of the label to add to what Cellarion is told. It is shown beside the wine before it is sent. */
    fun photoToSend(telling: TellModel) = open(Screen.PhotoToSend(telling))

    /** The button on the camera screen, or a volume key. */
    fun takePhoto() {
        val telling = (screen as? Screen.PhotoToSend)?.telling ?: return camera.takePhoto()
        camera.takePhotoToSend { photo ->
            telling.photo = photo
            back()
        }
    }

    fun describe() = open(Screen.Describe(DescribeForm(inHand.lines, inHand.facts)))

    /** Back to the description, to say more about the wine or to correct it. The member's AI may have given it. */
    fun describeMore() {
        val before = steps.dropLastWhile { it.screen !is Screen.Describe }
        if (before.isEmpty()) describe() else go(before)
    }

    private fun open(next: Screen) = go(steps + Step(next, inHand))

    private fun show(only: Screen) = go(listOf(Step(only)))

    private fun go(to: List<Step>) {
        ask.cancel()
        look.cancel()
        camera.leave()
        connect.leave()
        (screen as? Screen.OwnAi)?.model?.leave()
        guess = null
        steps = to
        if (screen == Screen.Camera) camera.start(inHand)
        if (screen is Screen.PhotoToSend) camera.startToSend()
        // One that Cellarion only guessed would come back as if it were sure.
        unfinished.wine = (screen as? Screen.OneWine)?.takeIf { it.doubt == null }?.model?.wine?.id
    }

    // ---- Finding the wine

    fun notThisWine(shown: ShownWine) {
        val others = (shown as? ShownWine.Known)?.check?.others.orEmpty()
        when {
            steps.getOrNull(steps.size - 2)?.screen is Screen.WhichWine -> back()
            others.isEmpty() -> open(Screen.NotFound(hadCandidates = true))
            else -> open(Screen.WhichWine(others, asked = null))
        }
    }

    /** [asked]: what Cellarion was not sure about. */
    fun noneOfThese(asked: WineQuestion?) {
        if (asked is NewWine) ask.ask(asked.copy(noneOfTheCandidates = true))
        else open(Screen.NotFound(hadCandidates = true))
    }

    /** One of the others it could be. */
    fun itIs(wine: Wine) = ask.ask(KnownWine(wine.id))

    /** One photo is enough to see everything: so the likeliest wine is asked about at once, and the page says "probably". */
    private fun openLikeliest(of: List<Wine>, asked: WineQuestion, bottle: InHand, aiTrouble: AiTrouble? = null) {
        val likeliest = of.first()
        guess = Guess(likeliest, Doubt(of.drop(1), asked, aiTrouble), bottle)
        ask.ask(KnownWine(likeliest.id))
    }

    /** The likeliest wine did not come. Its name is known, so the member can still choose. */
    private fun guessFailed(question: WineQuestion): Boolean {
        val guess = guess?.takeIf { question == KnownWine(it.likeliest.id) } ?: return false
        openAnswer(Screen.WhichWine(listOf(guess.likeliest) + guess.doubt.others, guess.doubt.asked), guess.bottle)
        return true
    }

    private fun answered(question: WineQuestion, check: WineCheck) {
        guess?.let { guess ->
            this.guess = null
            if (question == KnownWine(guess.likeliest.id) && check is WineCheck.Sure) {
                return openWine(ShownWine.Known(check), guess.bottle, guess.doubt)
            }
        }
        val isPhoto = question is Label && question.lines.isNotEmpty() && screen == Screen.Camera
        if (isPhoto && check !is WineCheck.Sure && look.start(FirstLook(question, check))) return
        val bottle = bottleAfter(question, check)
        when (check) {
            is WineCheck.Sure -> openWine(ShownWine.Known(check), bottle)
            // A photo leads straight to a wine. Whoever typed a name chooses from the list: many wines can have it.
            is WineCheck.NotSure ->
                if (question is Label && screen == Screen.Camera) openLikeliest(check.candidates, question, bottle)
                else openAnswer(Screen.WhichWine(check.candidates, question), bottle)
            is WineCheck.NotKnown -> when {
                question is NewWine -> openWine(ShownWine.New(question, check.fit, check.similar.orEmpty()), bottle)
                question is Label && question.lines.isEmpty() -> camera.barcodeIsUnknown(question.barcode)
                else -> openAnswer(Screen.NotFound(hadCandidates = false), bottle)
            }
        }
    }

    /** The member's AI has looked at the photo too. What the phone found first is never worse than nothing. */
    private fun lookedTwice(first: FirstLook?, seen: Seen) {
        val read = first?.let { bottleAfter(it.question, it.check) } ?: inHand
        val before = read.copy(aiUse = read.aiUse + seen.use)
        fun with(facts: LabelFacts) = before.copy(year = facts.vintage ?: before.year, facts = facts)
        when (seen) {
            is Seen.Answered -> answeredAbout(seen, (first?.check as? WineCheck.NotSure)?.candidates.orEmpty(), with(seen.facts))
            is Seen.OnlyRead ->
                if (first != null) openFirst(first, with(seen.facts), asked = seen.question ?: first.question)
                // Nobody has said yet that Cellarion does not know it. The member sees what was read, and asks.
                else openAnswer(Screen.Describe(DescribeForm(inHand.lines, seen.facts)), with(seen.facts))
            is Seen.Nothing ->
                if (first != null) openFirst(first, before, aiTrouble = seen.why) else camera.nothingRead(seen.why)
        }
    }

    /** [candidates]: what Cellarion found with the phone's own reading. The AI can be wrong, so they stay in reach. */
    private fun answeredAbout(seen: Seen.Answered, candidates: List<Wine>, bottle: InHand) {
        when (val check = seen.check) {
            is WineCheck.Sure -> openWine(ShownWine.Known(check.copy(others = candidates - check.wine)), bottle)
            is WineCheck.NotSure -> openLikeliest(check.candidates, seen.question, bottle)
            is WineCheck.NotKnown ->
                if (candidates.isEmpty()) openWine(ShownWine.New(seen.question, check.fit, check.similar.orEmpty()), bottle)
                // "None of these" then leads to what the AI read.
                else openLikeliest(candidates, seen.question, bottle)
        }
    }

    private fun openFirst(
        first: FirstLook,
        bottle: InHand,
        asked: WineQuestion = first.question,
        aiTrouble: AiTrouble? = null,
    ) {
        val candidates = (first.check as? WineCheck.NotSure)?.candidates
        if (candidates != null) openLikeliest(candidates, asked, bottle, aiTrouble)
        else openAnswer(Screen.NotFound(hadCandidates = false, aiTrouble), bottle)
    }

    private fun bottleAfter(question: WineQuestion, check: WineCheck): InHand {
        val year = check.read?.vintage
        return when {
            // The camera has sent the lines from before along, so this is all that was read.
            question is Label && screen == Screen.Camera && question.lines.isNotEmpty() ->
                inHand.copy(lines = question.lines, year = year)
            // A barcode or a typed name was asked about alone, and forgets nothing that was read before.
            question is Label -> InHand(
                question.lines + inHand.lines, year ?: inHand.year, question.barcode ?: inHand.barcode,
                aiUse = inHand.aiUse,
            )
            // The camera itself asks only about labels. So this is the wine from before Android closed the app.
            question is KnownWine && screen == Screen.Camera -> InHand(year = unfinished.year)
            else -> inHand
        }
    }

    private fun openWine(wine: ShownWine, bottle: InHand, doubt: Doubt? = null) {
        // On a slow network the member can be on another screen by now, and nothing may lead away from that.
        fun ifStillShown(lead: () -> Unit) {
            if ((screen as? Screen.OneWine)?.model?.wine === wine) lead()
        }
        val model = WineModel(
            wine, bottle.year, api, account, unfinished, viewModelScope,
            onKnown = { known -> ifStillShown { ask.ask(KnownWine(known.id)) } },
            onWhichWine = { wines, asked -> ifStillShown { open(Screen.WhichWine(wines, asked)) } },
            // Words about the wine that the AI read say nothing about the one it was corrected to.
            notes = (wine as? ShownWine.New)?.let { new -> bottle.facts?.takeIf { it.isAbout(new.wine) } }?.let(::notesOn),
        )
        openAnswer(Screen.OneWine(model, doubt), bottle)
    }

    private fun notesOn(facts: LabelFacts): AiNotes? {
        notes?.takeIf { it.facts == facts }?.let { return it }
        val provider = ai.settings?.provider ?: return null
        return AiNotes(facts, provider, ai, viewModelScope).also { notes = it }
    }

    /**
     * A photo or a typed name is a new try to find the bottle. Its answer takes the place of the earlier ones: Back
     * leads to the next bottle, and not through one "not found" after the other. Below it stay the first camera and the
     * typed name, with nothing in hand, so that the next bottle does not get the lines or the year of this one.
     *
     * A wine that was picked or described belongs to the same try, and Back leads to where that was done.
     */
    private fun openAnswer(next: Screen, bottle: InHand) {
        val below = when (screen) {
            Screen.Camera -> steps.take(1)
            is Screen.TypeName -> steps.take(1) + Step(screen)
            else -> steps
        }
        go(below + Step(next, bottle))
        // Cellarion could not say yet who is connected, and it answers now. Until it has, no AI helps with a label.
        if (ai.hasKey && !ai.isOn) viewModelScope.launch { updateAccount() }
    }

    // ---- The connection

    /** [keepServer]: the member wants to connect to their own server again, and not type its address once more. */
    fun removeConnection(keepServer: Boolean) {
        if (isRemoving) return
        isRemoving = true
        viewModelScope.launch {
            // To the end, also when the member closes the app. The connection goes last: while it is there, the member
            // sees that they are not done, whatever stopped this halfway.
            val told = withContext(NonCancellable) {
                ai.forget()
                account.forget()
                servers.current.connection.remove().also { if (!keepServer) servers.useUsual() }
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
        account.openAnew()
        ai.startsAnew()
        // On the other screens the member only changed what the app may do, and goes on where they were.
        if (steps.first().screen != Screen.Camera) showFirstScreen()
        updateAccount()
    }

    /** The wine that was on the screen when Android closed the app is asked about again. */
    private fun showFirstScreen() {
        if (Right.WINE_MATCH !in account.rights) return show(Screen.AskMissing)
        // Read it first: showing the camera forgets it.
        val wine = unfinished.wine
        show(Screen.Camera)
        if (wine != null) ask.ask(KnownWine(wine))
    }

    private suspend fun updateAccount() {
        (api.me() as? Reply.Ok)?.let {
            account.update(it.value)
            ai.isUsedBy(it.value.id)
        }
        val isSaid = screen == Screen.Connect || screen == Screen.AskMissing
        if (Right.WINE_MATCH !in account.rights && !isSaid) show(Screen.AskMissing)
    }

    private fun failed(why: Failure) {
        when (why) {
            Failure.ConnectionEnded -> viewModelScope.launch {
                (screen as? Screen.OwnAi)?.model?.leave()
                account.forget()
                // Their AI key stays: they did not ask for this, and it is long to type. The first screen says so.
                ai.waits()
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
