package live.changewatch.identity.application

import live.changewatch.identity.domain.Account

data class Credentials(
    val account: Account,
    val token: String,
)
