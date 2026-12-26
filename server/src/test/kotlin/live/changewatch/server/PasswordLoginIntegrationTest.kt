package live.changewatch.server

import org.junit.jupiter.api.Test
import org.springframework.http.HttpMethod
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PasswordLoginIntegrationTest : MonitoringIntegrationTestSupport() {
    private val password = "correct test passphrase"

    @Test
    fun `password registration issues an expiring token and later logins reuse the account`() {
        val request = mapOf("name" to "Nikita", "login" to "Nikita_1", "password" to password)
        val registration = call(HttpMethod.POST, "/accounts", body = request)
        val credentials = node(registration, 201)
        assertEquals("no-store", registration.headers.cacheControl)
        assertTrue(Instant.parse(credentials["expiresAt"].asText()).isAfter(Instant.now()))
        assertEquals(409, call(HttpMethod.POST, "/accounts", body = request + ("login" to "nikita_1")).statusCode.value())

        val login = call(HttpMethod.POST, "/auth/login", body = passwordRequest("NIKITA_1"))
        val session = node(login)
        assertEquals("no-store", login.headers.cacheControl)
        assertEquals(credentials["account"], session["account"])
        val firstToken = credentials["token"].asText()
        val secondToken = session["token"].asText()
        assertNotEquals(firstToken, secondToken)
        assertEquals(session["account"], node(call(HttpMethod.GET, "/me", firstToken)))
        assertEquals(session["account"], node(call(HttpMethod.GET, "/me", secondToken)))
        assertNotEquals(password, jdbc.queryForObject("SELECT password_hash FROM identity.accounts", String::class.java))

        jdbc.update("UPDATE identity.login_sessions SET expires_at = now()")
        assertEquals(401, call(HttpMethod.GET, "/me", firstToken).statusCode.value())
        assertEquals(401, call(HttpMethod.GET, "/me", secondToken).statusCode.value())
        assertEquals(session["account"], node(call(HttpMethod.POST, "/auth/login", body = passwordRequest("nikita_1")))["account"])
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM identity.login_sessions", Int::class.java))
    }

    @Test
    fun `existing bearer account enables password login without losing its monitors or token`() {
        val token = register()
        val monitorId = monitor(token, source(token))
        val second = register("Other")
        val body = passwordRequest("student")
        assertEquals(401, call(HttpMethod.PUT, "/me/password", body = body).statusCode.value())
        assertEquals(204, call(HttpMethod.PUT, "/me/password", token, body).statusCode.value())
        assertEquals(409, call(HttpMethod.PUT, "/me/password", second, body).statusCode.value())
        assertEquals(409, call(HttpMethod.PUT, "/me/password", token, passwordRequest("new_login")).statusCode.value())
        val login = node(call(HttpMethod.POST, "/auth/login", body = body))
        assertEquals(node(call(HttpMethod.GET, "/me", token)), login["account"])
        assertEquals(monitorId, node(call(HttpMethod.GET, "/monitors/$monitorId", login["token"].asText()))["id"].asText())
    }

    @Test
    fun `unknown login and incorrect password produce identical errors`() {
        val body = mapOf("name" to "Nikita", "login" to "student")
        assertEquals(400, call(HttpMethod.POST, "/accounts", body = body).statusCode.value())
        assertEquals(400, call(HttpMethod.POST, "/accounts", body = body + ("password" to "short")).statusCode.value())
        node(call(HttpMethod.POST, "/accounts", body = body + ("password" to password)), 201)
        val unknown = node(call(HttpMethod.POST, "/auth/login", body = passwordRequest("unknown")), 401)
        val invalid = node(call(HttpMethod.POST, "/auth/login", body = passwordRequest("student", "wrong test passphrase")), 401)
        assertEquals(unknown, invalid)
    }

    private fun passwordRequest(
        login: String,
        value: String = password,
    ) = mapOf("login" to login, "password" to value)
}
