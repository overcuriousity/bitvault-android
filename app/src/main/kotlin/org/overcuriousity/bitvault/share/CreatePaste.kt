package org.overcuriousity.bitvault.share

import org.overcuriousity.bitvault.api.Api
import org.overcuriousity.bitvault.api.Created
import org.overcuriousity.bitvault.api.Options
import org.overcuriousity.bitvault.api.Progress
import org.overcuriousity.bitvault.api.ServerConfig

/** A share that is over a limit of the server; `message` is one plain sentence for the user. */
class LimitError(message: String) : Exception(message)

class CreatePaste(private val api: Api) {
    /**
     * Checks limits first, then creates. Throws ApiError or LimitError(message).
     * Files whose size is unknown (null) skip the size checks and are left to the server's own limit;
     * they never make this fail. Wipes `password` when done, whether it returns or throws.
     */
    suspend operator fun invoke(
        incoming: Incoming,
        config: ServerConfig,
        options: Options,
        password: CharArray?,
        progress: (Progress) -> Unit,
    ): Created {
        try {
            checkLimits(incoming, config, options)
            val text = incoming.text
            return if (options.privacy == "secret") {
                if (password == null || password.isEmpty()) throw LimitError("Enter a password for the secret paste.")
                api.createSecret(text, incoming.files, options, password, progress)
            } else {
                api.create(text, incoming.files, options, password)
            }
        } finally {
            password?.fill('\u0000')
        }
    }

    private fun checkLimits(incoming: Incoming, config: ServerConfig, options: Options) {
        val mb = 1L shl 20
        incoming.text?.let {
            if (it.toByteArray(Charsets.UTF_8).size > config.textLimitBytes) {
                throw LimitError("The text can be at most ${config.textLimitBytes / 1024} KB.")
            }
        }
        if (options.privacy == "secret" &&
            incoming.files.any { (it.size ?: 0L) > config.maxSecretFileMb * mb }
        ) {
            throw LimitError("Secret files can be at most ${config.maxSecretFileMb} MB.")
        }
        if (incoming.files.sumOf { it.size ?: 0L } > config.maxFileMb * mb) {
            throw LimitError("Files can be at most ${config.maxFileMb} MB together.")
        }
    }
}
