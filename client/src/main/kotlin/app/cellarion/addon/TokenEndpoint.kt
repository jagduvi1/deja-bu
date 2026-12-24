package app.cellarion.addon

/**
 * Where keys are made and ended. In the failures of [exchange] and [refresh], [Failure.ConnectionEnded] means that the
 * server no longer takes what was sent. Every other failure can pass.
 */
interface TokenEndpoint {
    /** Turns the code from the sign-in page into the first keys. A code works once. */
    suspend fun exchange(code: Secret, verifier: Secret, returnAddress: String): Reply<Keys>

    /** Turns a refresh key into two new keys. The old two are dead from then on. */
    suspend fun refresh(refreshKey: Secret): Reply<Keys>

    /** Ends a connection. True when the server has heard it. */
    suspend fun revoke(refreshKey: Secret): Boolean
}
