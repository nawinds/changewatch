package live.changewatch.identity.application.port

import live.changewatch.identity.domain.Account

interface AccountRepository {
    fun create(
        account: Account,
        tokenHash: String,
    )

    fun byTokenHash(hash: String): Account?
}
