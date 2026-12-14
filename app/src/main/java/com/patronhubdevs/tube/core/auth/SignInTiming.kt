package com.patronhubdevs.tube.core.auth

/**
 * Credential Manager reports a user cancellation and a system-side rejection with the same exception
 * (GetCredentialCancellationException). The only observable difference is time: a person needs more than a
 * second or two to read the account chooser and tap, while Google closing the sheet because the app's
 * OAuth setup was rejected happens almost immediately. This is evidence, not proof.
 */
object SignInTiming {
    const val QUICK_CANCEL_MS = 1500L

    fun cancelledTooFastForAPerson(elapsedMs: Long): Boolean = elapsedMs < QUICK_CANCEL_MS

    fun quickCancelMessage(elapsedMs: Long): String =
        "Google closed the account chooser after $elapsedMs ms. That is too fast for a person to have chosen, " +
            "which usually means Google rejected the app's setup rather than you cancelling. Check, in the same " +
            "Google Cloud project: (1) the ID entered in the app is the Web application client's ID, not the Android client's; " +
            "(2) an Android OAuth client exists for package com.patronhubdevs.tube with this build's SHA-1 " +
            "(Settings › API diagnostics shows both); (3) your Google account is listed under Test users on the OAuth consent screen. " +
            "Google changes can take a few minutes to apply."

    fun slowCancelMessage(elapsedMs: Long): String = "The account chooser was closed after ${elapsedMs / 1000.0} s (treated as you cancelling)."
}
