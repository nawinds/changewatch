package live.changewatch.identity.adapter.jdbc

import live.changewatch.identity.application.port.AccountRepository
import live.changewatch.identity.domain.Account
import org.springframework.jdbc.core.JdbcTemplate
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
                "SELECT id, name FROM identity.accounts WHERE token_hash = ?",
                { rs, _ -> Account(rs.getObject("id", UUID::class.java), rs.getString("name")) },
                hash,
            ).firstOrNull()
}
