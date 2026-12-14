package org.overcuriousity.bitvault.api

/** Every failure the API client reports; `message` is the one plain sentence shown to the user. */
sealed class ApiError(override val message: String) : Exception(message) {
    object Unreachable : ApiError("The server could not be reached. Check the address and your connection.")
    object Certificate : ApiError(
        "The server's certificate is not trusted by this phone. Use a certificate from a public authority such as Let's Encrypt.",
    )

    /** 404 on /api/v1/config. */
    object TooOld : ApiError("This server is too old for the app. Update bitvault to 2026.12.1 or later.")

    /** 403 on create. */
    object UploaderPassword : ApiError("The uploader password is missing or wrong. Check it in Settings.")
    object TooLarge : ApiError("That is too large for this server. Share less, or fewer files at once.")
    object RateLimited : ApiError("Too many pastes in a short time. Wait a minute and try again.")

    /** 422 and other refusals; carries the server's own sentence. */
    class Invalid(val serverMessage: String) : ApiError(serverMessage)
    object FileUnreadable : ApiError("That file could not be read. Share it again.")
    object Redirected : ApiError("The server redirected elsewhere. Enter its final https address in Settings.")
    object Server : ApiError("The server had a problem. Try again later.")
}
