package app.cellarion.scan.wine

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cellarion.addon.CellarionApi
import app.cellarion.addon.LabelPhoto
import app.cellarion.addon.NewTip
import app.cellarion.addon.NewWine
import app.cellarion.addon.Reply
import app.cellarion.addon.Telling
import app.cellarion.addon.Wine
import app.cellarion.addon.WineToAdd
import app.cellarion.scan.Unfinished
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Tells Cellarion about a wine that it does not know, so that somebody checks it and adds it. The member may only be
 * looking, so nothing is told until they press the button.
 */
class TellModel(
    private val wine: NewWine,
    private val api: CellarionApi,
    private val unfinished: Unfinished,
    private val scope: CoroutineScope,
    private val onKnown: (Wine) -> Unit,
    private val onWhichWine: (List<Wine>, WineToAdd) -> Unit,
) {
    var state: AddState by mutableStateOf(AddState.NotYet)
        private set

    /** Only when the member has added one. It is nowhere but here, until it is sent or the member leaves the page. */
    var photo: LabelPhoto? by mutableStateOf(null)

    fun tell() {
        if (state == AddState.Sending || state is AddState.Done) return
        val tip = NewTip(wine, photo)
        state = AddState.Sending
        scope.launch {
            val reply = api.tell(tip, unfinished.keyFor(tip))
            unfinished.answered(tip, reply)
            if (reply is Reply.Ok) photo = null
            state = when (reply) {
                is Reply.Failed -> AddState.Failed(reply.why)
                is Reply.Ok -> when (val telling = reply.value) {
                    Telling.Done -> AddState.Done(wine = null)
                    is Telling.Known -> AddState.NotYet.also { onKnown(telling.wine) }
                    is Telling.WhichWine -> AddState.NotYet.also { onWhichWine(telling.candidates, wine) }
                }
            }
        }
    }
}
