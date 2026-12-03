package live.changewatch.server

import live.changewatch.monitoring.adapter.jdbc.JdbcMonitoringUnitOfWork
import live.changewatch.monitoring.application.MonitorService
import live.changewatch.monitoring.application.error.UpstreamFailure
import live.changewatch.monitoring.domain.sheet.Table
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpMethod
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MonitoringHttpIntegrationTest : MonitoringIntegrationTestSupport() {
    @Autowired
    private lateinit var manager: PlatformTransactionManager

    @Test
    fun `HTTP flow shares fetches persists history applies rules and survives fresh service instance`() {
        val token = register()
        val other = register("Other")
        val source = source(token)
        assertEquals(source, source(other))
        val first = monitor(token, source)
        val second = monitor(other, source, "VALUE_APPEARED")
        assertEquals(0, node(call(HttpMethod.POST, "/monitors/$first/check", token))["changes"].asInt())
        assertEquals(1, fetcher.calls.get())
        assertTrue(node(call(HttpMethod.GET, "/monitors/$second", other))["initialized"].asBoolean())
        assertEquals(409, call(HttpMethod.POST, "/monitors/$second/check", other).statusCode.value())
        clock.advance()
        fetcher.table = Table(listOf("Lab 1", "Student"), listOf(listOf("10", "Someone"), listOf("8", "Nikita")))
        assertEquals(2, node(call(HttpMethod.POST, "/monitors/$first/check", token))["changes"].asInt())
        assertEquals("8", history(token, first).single()["newValue"].asText())
        assertTrue(history(other, second).single()["matchesRule"].asBoolean())
        clock.advance()
        fetcher.table = Table(listOf("Student", "Lab 1"), listOf(listOf("Nikita", "9")))
        node(call(HttpMethod.POST, "/monitors/$first/check", token))
        assertEquals(2, history(other, second).size())
        assertEquals(1, history(other, second, "?matchedOnly=true").size())
        clock.advance()
        node(call(HttpMethod.POST, "/monitors/$first/check", token))
        assertEquals(2, history(token, first).size())
        val fresh = MonitorService(JdbcMonitoringUnitOfWork(jdbc, TransactionTemplate(manager), json))
        val owner = UUID.fromString(node(call(HttpMethod.GET, "/me", token))["id"].asText())
        assertEquals("9", fresh.get(owner, UUID.fromString(first)).values["Lab 1"])
        assertEquals(2, fresh.history(owner, UUID.fromString(first), 50, 0, false).size)
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM sources WHERE last_checked_at IS NOT NULL", Int::class.java))
        val hashes = jdbc.queryForList("SELECT token_hash FROM identity.accounts", String::class.java)
        assertTrue(hashes.all { it.length == 64 && it != token })
        assertEquals(1, node(call(HttpMethod.GET, "/monitors?limit=1", token)).size())
        node(call(HttpMethod.PATCH, "/monitors/$first", token, mapOf("active" to false)))
        assertFalse(node(call(HttpMethod.GET, "/monitors/$first", token))["active"].asBoolean())
        assertEquals(204, call(HttpMethod.DELETE, "/monitors/$first", token).statusCode.value())
        assertEquals(404, call(HttpMethod.GET, "/monitors/$first", token).statusCode.value())
        assertEquals(
            0,
            jdbc.queryForObject(
                "SELECT count(*) FROM changes WHERE monitor_id = ?",
                Int::class.java,
                UUID.fromString(first),
            ),
        )
    }

    @Test
    fun `validation authorization ownership and HTTP errors`() {
        assertEquals(401, call(HttpMethod.GET, "/monitors").statusCode.value())
        val unauthorized = call(HttpMethod.GET, "/monitors", "invalid")
        assertEquals(401, unauthorized.statusCode.value())
        assertEquals("Bearer", unauthorized.headers.getFirst("WWW-Authenticate"))
        assertEquals(400, call(HttpMethod.POST, "/accounts", body = mapOf("name" to " ")).statusCode.value())
        val token = register()
        assertEquals(
            400,
            call(
                HttpMethod.POST,
                "/sources",
                token,
                mapOf("spreadsheetId" to "https://localhost", "intervalSeconds" to 1),
            ).statusCode.value(),
        )
        val source = source(token)
        val monitor = monitor(token, source)
        val other = register()
        for (path in listOf("/monitors/$monitor", "/monitors/$monitor/changes")) {
            assertEquals(404, call(HttpMethod.GET, path, other).statusCode.value())
        }
        assertEquals(404, call(HttpMethod.DELETE, "/monitors/$monitor", other).statusCode.value())
        assertEquals(404, call(HttpMethod.POST, "/monitors/$monitor/check", other).statusCode.value())
        assertEquals(400, call(HttpMethod.GET, "/monitors/not-a-uuid", token).statusCode.value())
        assertEquals(400, call(HttpMethod.GET, "/monitors?limit=0", token).statusCode.value())
        assertEquals(400, call(HttpMethod.PATCH, "/monitors/$monitor", token, "{}").statusCode.value())
        assertEquals(400, call(HttpMethod.PATCH, "/monitors/$monitor", token, "{\"active\":null}").statusCode.value())
        assertEquals(
            400,
            call(HttpMethod.PATCH, "/monitors/$monitor", token, "{\"active\":true,\"typo\":true}").statusCode.value(),
        )
        assertEquals(405, call(HttpMethod.PUT, "/monitors/$monitor", token).statusCode.value())
        assertEquals(200, http.getForEntity("/actuator/health", String::class.java).statusCode.value())
    }

    @Test
    fun `upstream errors and missing rows keep last good state and recover without false removals`() {
        val token = register()
        val source = source(token)
        val monitor = monitor(token, source)
        fetcher.table = Table(listOf("Student", "Lab 1"), listOf(listOf("Nikita", "8")))
        node(call(HttpMethod.POST, "/monitors/$monitor/check", token))
        clock.advance()
        fetcher.failure = UpstreamFailure("Google Sheets returned HTTP 503")
        assertEquals(502, call(HttpMethod.POST, "/monitors/$monitor/check", token).statusCode.value())
        assertTrue(node(call(HttpMethod.GET, "/sources/$source", token))["lastError"].asText().contains("503"))
        assertEquals("8", node(call(HttpMethod.GET, "/monitors/$monitor", token))["values"]["Lab 1"].asText())
        assertEquals(0, history(token, monitor).size())
        clock.advance()
        fetcher.failure = null
        fetcher.table = Table(listOf("Student", "Lab 1"), listOf(listOf("Other", "9")))
        assertEquals(1, node(call(HttpMethod.POST, "/monitors/$monitor/check", token))["monitorErrors"].asInt())
        assertEquals(0, history(token, monitor).size())
        clock.advance()
        fetcher.table = Table(listOf("Student", "Lab 1"), listOf(listOf("Nikita", "9")))
        node(call(HttpMethod.POST, "/monitors/$monitor/check", token))
        val change = history(token, monitor).single()
        assertEquals("8", change["oldValue"].asText())
        assertEquals("9", change["newValue"].asText())
        assertTrue(node(call(HttpMethod.GET, "/monitors/$monitor", token))["lastError"].isNull)
    }
}
