package app.cellarion.addon

sealed interface Reply<out T> {
    data class Ok<T>(val value: T) : Reply<T>
    data class Failed(val why: Failure) : Reply<Nothing>
}

/** Every way a call can fail that an app would show differently. */
sealed interface Failure {
    /** The request did not leave the phone. */
    data object NoNetwork : Failure

    /**
     * The server could not prove who it is: this phone does not trust its certificate, or it is for another address.
     * Nothing was sent.
     */
    data object NotTrusted : Failure

    /** The request was sent, and no answer came. It may have worked: send it again with the same [RequestKey]. */
    data object NoAnswer : Failure

    /** The member removed the app or changed their password. The keys are deleted: they have to connect again. */
    data object ConnectionEnded : Failure

    /**
     * Cellarion makes a new key for this member and then refuses it. It does so when they have asked to delete their
     * account, and they have a week to change their mind. The keys are kept: ask again the next day.
     */
    data object NotLetIn : Failure

    /**
     * Cellarion does not answer this add-on now: all are switched off, this one was stopped, it does not know this app,
     * or the server is older than these calls. The keys are kept, because this can pass.
     */
    data object AddOnsOff : Failure

    /** The member did not allow this. */
    data class RightMissing(val right: Right) : Failure

    /** Too many calls. [seconds]: when it is worth asking again, null when the server did not say. */
    data class LimitReached(val limit: Limit, val seconds: Long?) : Failure

    /** The wine is not there any more, or this member cannot see it. */
    data object WineGone : Failure

    /** The cellar is not there any more, or the member may not change it any more. */
    data object CellarGone : Failure

    /** The server found a mistake in the request, so this is an error in the app. For a log, never for the screen. */
    data class Refused(val code: String?, val english: String?) : Failure

    /** The server is in trouble, or answered something this version cannot read. */
    data class ServerTrouble(val status: Int) : Failure
}

enum class Limit {
    /** This app has asked, or added, enough for this member today. */
    CALLS_TODAY,

    /** No more wines that Cellarion does not know can be added today. Known wines still can. */
    NEW_WINES_TODAY,

    /** As many wines as may wait for Cellarion's curators do, all told by this member. Tomorrow need not be better. */
    TOLD_WAITING,

    /** Too many calls from all members of this app together, in the last minutes. */
    THIS_APP,

    /** Too many calls from this network address. A phone network shares one address among strangers. */
    THIS_NETWORK,
}
