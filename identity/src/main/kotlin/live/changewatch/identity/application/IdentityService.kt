package live.changewatch.identity.application

import live.changewatch.identity.application.port.AccountRepository
import live.changewatch.identity.domain.Account
import live.changewatch.identity.domain.InvalidAccountName
import live.changewatch.identity.domain.Unauthenticated
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID

class IdentityService(
    private val accounts: AccountRepository,
) {
    fun register(name: String): Credentials {
        if (name.isBlank() || name.length > 100) throw InvalidAccountName("Name must contain 1..100 characters")
        val token = Base64.getUrlEncoder().withoutPadding().encodeToString(SecureRandom().generateSeed(32))
        val account = Account(UUID.randomUUID(), name.trim())
        accounts.create(account, hash(token))
        return Credentials(account, token)
    }

    fun authenticate(token: String): Account {
        if (!token.matches(Regex("[A-Za-z0-9_-]{43}"))) throw Unauthenticated()
        return accounts.byTokenHash(hash(token)) ?: throw Unauthenticated()
    }

    private fun hash(token: String) =
        MessageDigest
            .getInstance("SHA-256")
            .digest(token.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
