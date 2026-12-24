package app.cellarion.scan

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.SavedStateHandle
import app.cellarion.addon.CellarionApi
import app.cellarion.addon.Reply
import app.cellarion.addon.Right
import app.cellarion.addon.WineCheck
import app.cellarion.addon.WineQuestion
import app.cellarion.addon.fake.FakeCellarionApi
import app.cellarion.scan.camera.LabelReader
import kotlin.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/** The whole app without a phone. Cellarion answers from memory and at once, unless a test says otherwise. */
class TestApp(
    rights: Set<Right>? = Right.entries.toSet(),
    val saved: SavedStateHandle = SavedStateHandle(),
    val cellarion: PretendCellarion = PretendCellarion(usualDelay = Duration.ZERO),
    cameraPicture: @Composable (Modifier) -> Unit = { modifier -> Box(modifier) },
) {
    init {
        if (rights != null) cellarion.isConnected(rights)
    }

    val api: FakeCellarionApi get() = cellarion.api
    val reader = TestReader()

    /** What Cellarion says about the next wines, for answers that the fake has no wines for. */
    var nextAnswer: WineCheck? = null

    /** The addresses the app has opened in the browser. */
    val pages = mutableListOf<String>()
    private val parts = cellarion.partsWith(
        reader,
        openPage = { _, page -> pages.add(page) },
        cameraPicture,
        api = object : CellarionApi by cellarion.api {
            override suspend fun checkWine(question: WineQuestion) =
                nextAnswer?.let { Reply.Ok(it) } ?: cellarion.api.checkWine(question)
        },
    )
    val model by lazy { AppModel(parts, saved) }

    /** The member takes a photo, and this is what the phone reads on it. */
    fun photoOf(vararg lines: String) {
        reader.lines = lines.toList()
        model.camera.takePhoto()
    }
}

/** A label reader that sees what a test tells it. */
class TestReader : LabelReader {
    override val barcodes = MutableSharedFlow<String>(extraBufferCapacity = 100)
    var lines = emptyList<String>()
    var readsAfter = Duration.ZERO
    var photos = 0
    var isLit = false

    override suspend fun readLabel(): List<String> {
        photos++
        delay(readsAfter)
        return lines
    }

    override fun light(on: Boolean) {
        isLit = on
    }
}

/** Models start their work on the main thread, which a test without a phone does not have. */
@OptIn(ExperimentalCoroutinesApi::class)
class MainThreadRule : TestWatcher() {
    override fun starting(description: Description) = Dispatchers.setMain(UnconfinedTestDispatcher())
    override fun finished(description: Description) = Dispatchers.resetMain()
}
