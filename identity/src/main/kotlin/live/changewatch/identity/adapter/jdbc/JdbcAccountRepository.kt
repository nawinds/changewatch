package live.changewatch.identity.adapter.jdbc

import live.changewatch.identity.application.port.AccountRepository
import live.changewatch.identity.domain.Account
import live.changewatch.identity.domain.PasswordAccount
import live.changewatch.identity.domain.PasswordLoginConflict
import org.springframework.dao.DuplicateKeyException
import org.springframework.jdbc.core.JdbcTemplate
import java.sql.ResultSet
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class JdbcAccountRepository(
    private val jdbc: JdbcTemplate,
) : AccountRepository {
    override fun create(
        account: Account,
        tokenHash: String,
    ) {
        jdbc.update(
            "INSERT INTO identity.accounts(id, name, token_hash) VALUES (?, ?, ?)",
            account.id,
            account.name,
            tokenHash,
        )
    }

    override fun byTokenHash(hash: String): Account? =
        jdbc
            .query(
                """
                SELECT id, name FROM identity.accounts WHERE token_hash = ?
                UNION ALL
                SELECT a.id, a.name FROM identity.login_sessions s
                JOIN identity.accounts a ON a.id = s.account_id
                WHERE s.token_hash = ? AND s.expires_at > now()
                """.trimIndent(),
                { rs, _ -> rs.account() },
                hash,
                hash,
            ).firstOrNull()

    override fun createWithPassword(
        account: Account,
        login: String,
        passwordHash: String,
        tokenHash: String,
        expiresAt: Instant,
    ) {
        val inserted =
            jdbc.update(
                """
                WITH new_account AS (
                    INSERT INTO identity.accounts(id, name, login, password_hash) VALUES (?, ?, ?, ?)
                    ON CONFLICT (login) DO NOTHING
                    RETURNING id
                )
                INSERT INTO identity.login_sessions(token_hash, account_id, expires_at)
                SELECT ?, id, ? FROM new_account
                """.trimIndent(),
                account.id,
                account.name,
                login,
                passwordHash,
                tokenHash,
                expiresAt.atOffset(ZoneOffset.UTC),
            )
        if (inserted == 0) throw PasswordLoginConflict("Login is already in use")
    }

    override fun byLogin(login: String): PasswordAccount? =
        jdbc
            .query(
                "SELECT id, name, password_hash FROM identity.accounts WHERE login = ?",
                { rs, _ -> PasswordAccount(rs.account(), rs.getString("password_hash")) },
                login,
            ).firstOrNull()

    override fun enablePassword(
        accountId: UUID,
        login: String,
        passwordHash: String,
    ) {
        val updated =
            try {
                jdbc.update(
                    "UPDATE identity.accounts SET login = ?, password_hash = ? WHERE id = ? AND login IS NULL",
                    login,
                    passwordHash,
                    accountId,
                )
            } catch (_: DuplicateKeyException) {
                throw PasswordLoginConflict("Login is already in use")
            }
        if (updated == 0) throw PasswordLoginConflict("Password login is already enabled")
    }

    override fun createSession(
        accountId: UUID,
        tokenHash: String,
        expiresAt: Instant,
    ) {
        jdbc.update(
            """
            WITH expired AS (
                DELETE FROM identity.login_sessions WHERE account_id = ? AND expires_at <= now()
            )
            INSERT INTO identity.login_sessions(token_hash, account_id, expires_at) VALUES (?, ?, ?)
            """.trimIndent(),
            accountId,
            tokenHash,
            accountId,
            expiresAt.atOffset(ZoneOffset.UTC),
        )
    }

    private fun ResultSet.account() = Account(getObject("id", UUID::class.java), getString("name"))
}
