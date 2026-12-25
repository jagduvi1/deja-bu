package app.cellarion.scan

import androidx.compose.foundation.text.input.TextFieldState
import app.cellarion.addon.Vintage
import app.cellarion.addon.Wine
import app.cellarion.addon.WineQuestion
import app.cellarion.ai.AiTrouble
import app.cellarion.ai.AiUse
import app.cellarion.ai.LabelFacts
import app.cellarion.scan.ai.OwnAiModel
import app.cellarion.scan.connect.OwnServerForm
import app.cellarion.scan.find.DescribeForm
import app.cellarion.scan.wine.TellModel
import app.cellarion.scan.wine.WineModel

/** What the member can be looking at. A screen holds what it needs, so going back shows it as it was. */
sealed interface Screen {
    /** Until the phone knows whether it is connected. Nothing is shown. */
    data object Opening : Screen
    data object Connect : Screen

    /** The member runs Cellarion themselves, and says where. */
    class OwnServer(val form: OwnServerForm) : Screen

    /** Connected, and not allowed to ask about a wine. Without that the app can do nothing. */
    data object AskMissing : Screen

    data object Camera : Screen
    class TypeName(val field: TextFieldState = TextFieldState()) : Screen

    /** [asked]: what Cellarion was not sure about. */
    class WhichWine(val wines: List<Wine>, val asked: WineQuestion?) : Screen

    /** [hadCandidates]: the member saw some wines and said that it is none of them. */
    class NotFound(val hadCandidates: Boolean, val aiTrouble: AiTrouble? = null) : Screen
    class Describe(val form: DescribeForm) : Screen

    /** [doubt]: not null when Cellarion is not sure that it is this one. */
    class OneWine(val model: WineModel, val doubt: Doubt? = null) : Screen

    /** The camera once more, for a photo that goes to Cellarion with a wine it does not know. */
    class PhotoToSend(val telling: TellModel) : Screen
    data object Settings : Screen
    class OwnAi(val model: OwnAiModel) : Screen
}

/**
 * The likeliest wine is shown, and these are the others it could be. [asked]: what Cellarion was not sure about.
 * [aiTrouble]: why the member's AI did not help.
 */
class Doubt(val others: List<Wine>, val asked: WineQuestion, val aiTrouble: AiTrouble? = null)

/**
 * The bottle in the member's hand, as far as the phone could read it. [barcode] is one that Cellarion knew, and [facts]
 * are what the member's own AI read. [aiUse] is what that took, all photos of this bottle together.
 */
data class InHand(
    val lines: List<String> = emptyList(),
    val year: Vintage? = null,
    val barcode: String? = null,
    val facts: LabelFacts? = null,
    val aiUse: AiUse? = null,
)

/** A screen, and the bottle that is in hand there. Each has its own, so going back brings back that bottle too. */
class Step(val screen: Screen, val inHand: InHand = InHand())
