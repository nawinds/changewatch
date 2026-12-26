package live.changewatch.identity.application

import live.changewatch.identity.application.port.AccountRepository
import live.changewatch.identity.domain.Account
import live.changewatch.identity.domain.InvalidAccountName
import live.changewatch.identity.domain.InvalidPasswordLogin
import live.changewatch.identity.domain.PasswordLoginBusy
import live.changewatch.identity.domain.Unauthenticated
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Base64
import java.util.HexFormat
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Semaphore

class IdentityService(
    private val accounts: AccountRepository,
) {
    private val random = SecureRandom()
    private val loginPattern = Regex("[a-zA-Z0-9._-]{3,32}")
    private val tokenPattern = Regex("[A-Za-z0-9_-]{43}")
    private val passwordSlots = Semaphore(2)
    private val passwordEncoder =
        Pbkdf2PasswordEncoder("", 16, 600_000, Pbkdf2PasswordEncoder.SecretKeyFactoryAlgorithm.PBKDF2WithHmacSHA256)
    private val dummyHash = passwordEncoder.encode(newToken())

    fun register(name: String): Credentials {
        val account = newAccount(name)
        val token = newToken()
        accounts.create(account, hash(token))
        return Credentials(account, token)
    }

    fun registerWithPassword(
        name: String,
        login: String,
        password: String,
    ): Credentials {
        val account = newAccount(name)
        val normalized = validatePasswordLogin(login, password)
        val passwordHash = passwordWork { passwordEncoder.encode(password) }
        val token = newToken()
        val expiresAt = Instant.now().plus(30, ChronoUnit.DAYS)
        accounts.createWithPassword(account, normalized, passwordHash, hash(token), expiresAt)
        return Credentials(account, token, expiresAt)
    }

    fun login(
        login: String,
        password: String,
    ): Credentials {
        if (!loginPattern.matches(login) || !validPasswordLength(password)) throw Unauthenticated()
        val existing = accounts.byLogin(login.lowercase(Locale.ROOT))
        val matches = passwordWork { passwordEncoder.matches(password, existing?.passwordHash ?: dummyHash) }
        if (existing == null || !matches) throw Unauthenticated()
        val token = newToken()
        val expiresAt = Instant.now().plus(30, ChronoUnit.DAYS)
        accounts.createSession(existing.account.id, hash(token), expiresAt)
        return Credentials(existing.account, token, expiresAt)
    }

    fun enablePassword(
        token: String,
        login: String,
        password: String,
    ): Account {
        val account = authenticate(token)
        val normalized = validatePasswordLogin(login, password)
        val passwordHash = passwordWork { passwordEncoder.encode(password) }
        accounts.enablePassword(account.id, normalized, passwordHash)
        return account
    }

    fun authenticate(token: String): Account {
        if (!tokenPattern.matches(token)) throw Unauthenticated()
        return accounts.byTokenHash(hash(token)) ?: throw Unauthenticated()
    }

    private fun newAccount(name: String): Account {
        if (name.isBlank() || name.length > 100) throw InvalidAccountName("Name must contain 1..100 characters")
        return Account(UUID.randomUUID(), name.trim())
    }

    private fun validatePasswordLogin(
        login: String,
        password: String,
    ): String {
        if (!loginPattern.matches(login)) throw InvalidPasswordLogin("Login must match [A-Za-z0-9._-]{3,32}")
        if (!validPasswordLength(password)) throw InvalidPasswordLogin("Password must contain 15..128 characters")
        return login.lowercase(Locale.ROOT)
    }

    private fun validPasswordLength(password: String): Boolean = password.codePointCount(0, password.length) in 15..128

    private fun <T> passwordWork(action: () -> T): T {
        if (!passwordSlots.tryAcquire()) throw PasswordLoginBusy()
        try {
            return action()
        } finally {
            passwordSlots.release()
        }
    }

    private fun newToken(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(random::nextBytes))

    private fun hash(token: String) =
        HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8)))
}
