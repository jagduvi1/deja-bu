package app.cellarion.addon

import kotlinx.serialization.Serializable

/** [error] is English and for a log. [code] is the stable reason, and some answers have none. */
@Serializable
internal class ErrorWire(val error: String?, val code: String?, val right: String?)

/** What an answer that is no success means. [needs]: the right this call takes. 401 and 409 never come this far. */
internal fun Answer.failure(needs: Right): Failure {
    // Null when the answer is not Cellarion's own, for example the page of a firewall on the way.
    val said = bodyAs<ErrorWire>()
    return when {
        status == 403 && said?.code == "addon_right_missing" -> Failure.RightMissing(Right.named(said.right) ?: needs)
        // Switched off for everybody, or only this one: Cellarion can stop an add-on.
        status == 403 && said != null && (said.code == null || said.code == "addon_stopped") -> Failure.AddOnsOff
        status == 404 && said?.code == "wine_not_found" -> Failure.WineGone
        status == 404 && said?.code == "cellar_not_found" -> Failure.CellarGone
        // The call itself is not there: add-ons are switched off, or the server is an older one.
        status == 404 && said?.code == null -> Failure.AddOnsOff
        status == 429 -> Failure.LimitReached(limitNamed(said?.code), retryAfterSeconds)
        status in 400..499 && said != null -> Failure.Refused(said.code, said.error)
        else -> Failure.ServerTrouble(status)
    }
}

private fun limitNamed(code: String?) = when (code) {
    "addon_daily_limit" -> Limit.CALLS_TODAY
    "new_wine_limit" -> Limit.NEW_WINES_TODAY
    "told_wines_waiting" -> Limit.TOLD_WAITING
    "addon_busy" -> Limit.THIS_APP
    else -> Limit.THIS_NETWORK
}
