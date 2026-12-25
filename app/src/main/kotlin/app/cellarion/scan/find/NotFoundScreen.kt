package app.cellarion.scan.find

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.cellarion.ai.AiTrouble
import app.cellarion.scan.AppModel
import app.cellarion.scan.R
import app.cellarion.scan.ai.AiTroubleLine
import app.cellarion.scan.ai.CostOfTheAi
import app.cellarion.scan.ui.MainButton
import app.cellarion.scan.ui.Page
import app.cellarion.scan.ui.SecondButton
import app.cellarion.scan.ui.SmallText
import app.cellarion.scan.ui.Title

/** Not the end of the road: a second photo, typed words, or a description. */
@Composable
fun NotFoundScreen(app: AppModel, hadCandidates: Boolean, aiTrouble: AiTrouble?) {
    val title = stringResource(
        when {
            hadCandidates -> R.string.not_found_title
            app.servers.isOwn -> R.string.not_known_title_own
            else -> R.string.not_known_title
        },
    )
    Page(title, onBack = app::back) {
        Title(title)
        Spacer(Modifier.height(16.dp))
        aiTrouble?.let { AiTroubleLine(it, app.ai, Modifier.padding(bottom = 12.dp)) }
        Text(stringResource(R.string.not_found_ways), style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(24.dp))
        MainButton(stringResource(R.string.not_found_photo), app::photoOfTheSame)
        Spacer(Modifier.height(12.dp))
        SecondButton(stringResource(R.string.not_found_type), app::typeName)
        Spacer(Modifier.height(12.dp))
        SecondButton(stringResource(R.string.not_found_describe), app::describe)
        Spacer(Modifier.height(8.dp))
        SmallText(
            stringResource(
                if (app.servers.isOwn) R.string.not_found_describe_why_own else R.string.not_found_describe_why,
            ),
        )
        CostOfTheAi(app.aiUse, Modifier.padding(top = 24.dp))
    }
}
