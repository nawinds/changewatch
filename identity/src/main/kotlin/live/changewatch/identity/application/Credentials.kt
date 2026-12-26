package live.changewatch.identity.application

import live.changewatch.identity.domain.Account
import java.time.Instant

data class Credentials(
    val account: Account,
    val token: String,
    val expiresAt: Instant? = null,
)
