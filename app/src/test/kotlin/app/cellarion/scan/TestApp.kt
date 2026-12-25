package app.cellarion.scan

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.SavedStateHandle
import app.cellarion.addon.CellarionApi
import app.cellarion.addon.Failure
import app.cellarion.addon.KnownWine
import app.cellarion.addon.LabelPhoto
import app.cellarion.addon.Reply
import app.cellarion.addon.Right
import app.cellarion.addon.Server
import app.cellarion.addon.ServerCheck
import app.cellarion.addon.WineCheck
import app.cellarion.addon.WineQuestion
import app.cellarion.addon.fake.FakeCellarionApi
import app.cellarion.addon.fake.MemoryStore
import app.cellarion.addon.fake.Samples
import app.cellarion.scan.camera.CameraStatus
import app.cellarion.scan.ai.TestAi
import app.cellarion.scan.camera.LabelReader
import app.cellarion.scan.camera.ReadLabel
import app.cellarion.scan.connect.ConnectState
import app.cellarion.scan.connect.SignInTab
import kotlin.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/** The whole app without a phone. Cellarion answers from memory and at once, unless a test says otherwise. */
class TestApp(
    rights: Set<Right>? = Right.entries.toSet(),
    val saved: SavedStateHandle = SavedStateHandle(),
    /** True for a member who has chosen their own server before. */
    isOwnServer: Boolean = false,
    /** The Cellarion that is in use when the app starts. */
    val cellarion: PretendCellarion =
        PretendCellarion(Duration.ZERO, if (isOwnServer) OWN_SERVER else CELLARION_APP),
    /** For a test that needs a real browser tab. */
    openPage: (suspend (SignInTab, ConnectState.OpenPage) -> Boolean)? = null,
    cameraPicture: @Composable (Modifier) -> Unit = { modifier -> Box(modifier) },
) {
    init {
        if (rights != null) cellarion.isConnected(rights)
    }

    val api: FakeCellarionApi get() = cellarion.api
    val reader = TestReader()

    /** What Cellarion says about the next labels and names, for answers that the fake has no wines for. */
    var nextAnswer: WineCheck? = null

    /** Not null: Cellarion does not say who is connected, and answers everything else. */
    var whoIsItFails: Failure? = null

    /** The one that a test can change to: the member's own server, or the usual one. */
    val other = PretendCellarion(Duration.ZERO, if (isOwnServer) CELLARION_APP else OWN_SERVER)
    val ownServer = MemoryStore(if (isOwnServer) OWN_SERVER else null)

    /** What the app finds when it looks at the member's own server. */
    var found: suspend () -> ServerCheck = { ServerCheck.Good }

    /** The member's own AI. It is only asked when [TestAi.isOn] was called. */
    val ai = TestAi()

    /** The addresses the app has opened in the browser. */
    val pages = mutableListOf<String>()

    private val inUse = cellarion.toCellarion(
        object : CellarionApi by cellarion.api {
            override suspend fun checkWine(question: WineQuestion) =
                nextAnswer?.takeIf { question !is KnownWine }?.let { Reply.Ok(it) } ?: cellarion.api.checkWine(question)

            override suspend fun me() = whoIsItFails?.let { Reply.Failed(it) } ?: cellarion.api.me()
        },
    )
    private val parts = AppParts(
        Servers(
            usual = if (isOwnServer) other.toCellarion() else inUse,
            ownServer,
            check = { found() },
            cellarionAt = { if (it == cellarion.server) inUse else other.toCellarion() },
        ),
        reader,
        ai.parts,
        openPage ?: { _, page -> pages.add(page.page) },
        cameraPicture,
    )
    val model by lazy { AppModel(parts, saved) }

    /** The member takes a photo, and this is what the phone reads on it. */
    fun photoOf(vararg lines: String) {
        reader.lines = lines.toList()
        model.camera.takePhoto()
    }

    companion object {
        val OWN_SERVER = Server("https://wine.example.com/", CLIENT_ID)
    }
}

/** A label reader that sees what a test tells it. */
class TestReader : LabelReader {
    override val status = MutableStateFlow(CameraStatus.WORKS)
    override val barcodes = MutableSharedFlow<String>(extraBufferCapacity = 100)
    override var hasLight = true
    override val isLit = MutableStateFlow(false)

    /** Null: the photo fails. */
    var lines: List<String>? = emptyList()
    /** A photo to send, which nobody reads. Null: it fails. */
    var photo: LabelPhoto? = LabelPhoto(checkNotNull(Samples.pictureAt(Samples.PHOTO)))
    var readsAfter = Duration.ZERO
    var photos = 0

    /** The real text reader cannot: it goes on for a while when nobody waits any more. */
    var canBeStopped = true

    override suspend fun readLabel(withPhoto: Boolean): ReadLabel? = whenRead {
        lines?.let { ReadLabel(it, if (withPhoto) photo else null) }
    }

    override suspend fun photoToSend(): LabelPhoto? = whenRead { photo }

    private suspend fun <T> whenRead(result: () -> T): T {
        photos++
        if (canBeStopped) delay(readsAfter) else withContext(NonCancellable) { delay(readsAfter) }
        currentCoroutineContext().ensureActive()
        return result()
    }

    override fun light(on: Boolean) {
        isLit.value = on
    }
}

/** Models start their work on the main thread, which a test without a phone does not have. */
@OptIn(ExperimentalCoroutinesApi::class)
class MainThreadRule : TestWatcher() {
    private val time = TestCoroutineScheduler()

    fun waits(duration: Duration) = time.advanceTimeBy(duration)

    override fun starting(description: Description) = Dispatchers.setMain(UnconfinedTestDispatcher(time))
    override fun finished(description: Description) = Dispatchers.resetMain()
}
