package live.changewatch.identity.application.port

import live.changewatch.identity.domain.Account
import live.changewatch.identity.domain.PasswordAccount
import java.time.Instant
import java.util.UUID

interface AccountRepository {
    fun create(
        account: Account,
        tokenHash: String,
    )

    fun byTokenHash(hash: String): Account?

    fun createWithPassword(
        account: Account,
        login: String,
        passwordHash: String,
        tokenHash: String,
        expiresAt: Instant,
    )

    fun byLogin(login: String): PasswordAccount?

    fun enablePassword(
        accountId: UUID,
        login: String,
        passwordHash: String,
    )

    fun createSession(
        accountId: UUID,
        tokenHash: String,
        expiresAt: Instant,
    )
}
