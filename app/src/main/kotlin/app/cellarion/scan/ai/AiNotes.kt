package app.cellarion.scan.ai

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.cellarion.ai.AboutWine
import app.cellarion.ai.AiReply
import app.cellarion.ai.AiTrouble
import app.cellarion.ai.AiUse
import app.cellarion.ai.LabelFacts
import app.cellarion.ai.Provider
import app.cellarion.scan.R
import app.cellarion.scan.openLink
import app.cellarion.scan.ui.LinkButton
import app.cellarion.scan.ui.News
import app.cellarion.scan.ui.Rule
import app.cellarion.scan.ui.Working
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * What the member's AI says about a wine that Cellarion does not know: from what it knows itself, or from the web when
 * the member allowed that. It goes nowhere from here.
 */
class AiNotes(
    val facts: LabelFacts,
    /** Who says it. The member can change their AI later. */
    val provider: Provider,
    ai: Ai,
    scope: CoroutineScope,
) {
    var about: AboutWine? by mutableStateOf(facts.about?.let { AboutWine(it) })
        private set
    var isSearching by mutableStateOf(false)
        private set
    var trouble: AiTrouble? by mutableStateOf(null)
        private set

    /** What searching the web took. Reading the label is not in it. */
    var use: AiUse? by mutableStateOf(null)
        private set

    init {
        scope.launch {
            isSearching = true
            val reply = ai.search(facts)
            when (reply) {
                is AiReply.Ok -> about = reply.value
                is AiReply.Failed -> trouble = reply.why
                null -> Unit
            }
            use = reply?.use
            isSearching = false
        }
    }
}

/** Apart from what Cellarion says, with the name of who says it. */
@Composable
fun FromTheAi(notes: AiNotes, onCorrect: () -> Unit) {
    val (isOwn, aiName) = (notes.provider == Provider.OWN) to nameOf(notes.provider)
    val context = LocalContext.current
    Column(Modifier.padding(top = 16.dp)) {
        Rule()
        Text(
            if (isOwn) stringResource(R.string.ai_notes_own) else stringResource(R.string.ai_notes, aiName),
            Modifier.padding(top = 12.dp, bottom = 4.dp).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        val about = notes.about
        if (notes.isSearching) Working(stringResource(R.string.ai_searching), Modifier.padding(vertical = 8.dp))
        else about?.let { News(it.text) }
        notes.trouble?.let {
            News(wordsForASearch(it, aiName), Modifier.padding(top = 4.dp), MaterialTheme.typography.bodyMedium)
        }
        about?.sources?.forEach { page ->
            // A page can call itself anything, so its address stands beside its name.
            val words = stringResource(R.string.ai_source, page.title, page.host)
            LinkButton(words, { context.openLink(page.address) }, icon = R.drawable.open)
        }
        LinkButton(stringResource(R.string.ai_correct), onCorrect)
    }
}
