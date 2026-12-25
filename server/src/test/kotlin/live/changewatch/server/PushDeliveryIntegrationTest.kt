package live.changewatch.server

import live.changewatch.monitoring.domain.sheet.Table
import org.junit.jupiter.api.Test
import org.springframework.http.HttpMethod
import java.util.UUID
import kotlin.test.assertEquals

class PushDeliveryIntegrationTest : MonitoringIntegrationTestSupport() {
    @Test
    fun `matched changes queue delivery only for owner installations`() {
        val owner = register()
        val other = register("Other")
        val ownerInstallation = UUID.randomUUID()
        val otherInstallation = UUID.randomUUID()
        val ownerPath = "/push/installations/$ownerInstallation"

        fun registerInstallation(
            path: String,
            token: String?,
        ) = call(HttpMethod.PUT, path, token, mapOf("firebaseInstallationId" to "test-fid")).statusCode.value()

        assertEquals(401, registerInstallation(ownerPath, null))
        assertEquals(204, registerInstallation(ownerPath, owner))
        assertEquals(204, registerInstallation(ownerPath, owner))
        assertEquals(409, registerInstallation(ownerPath, other))
        assertEquals(204, registerInstallation("/push/installations/$otherInstallation", other))

        val source = source(owner)
        val matchedMonitor = monitor(owner, source, rule = "INCREASED")
        val unmatchedMonitor = monitor(owner, source, rule = "DECREASED")
        val checkPath = "/monitors/$matchedMonitor/check"
        node(call(HttpMethod.POST, checkPath, owner))
        clock.advance()
        fetcher.table = Table(listOf("Student", "Lab 1"), listOf(listOf("Nikita", "5")))
        node(call(HttpMethod.POST, checkPath, owner))
        clock.advance()
        fetcher.table = Table(listOf("Student", "Lab 1"), listOf(listOf("Nikita", "6")))
        node(call(HttpMethod.POST, checkPath, owner))

        val change = history(owner, matchedMonitor, "?matchedOnly=true").single()["id"].asText()
        assertEquals(0, history(owner, unmatchedMonitor, "?matchedOnly=true").size())
        assertEquals(
            listOf(change to ownerInstallation),
            jdbc.query("SELECT change_id, installation_id FROM push_deliveries") { row, _ ->
                row.getString("change_id") to row.getObject("installation_id", UUID::class.java)
            },
        )

        assertEquals(204, call(HttpMethod.DELETE, ownerPath, other).statusCode.value())
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM push_deliveries", Int::class.java))
        assertEquals(204, call(HttpMethod.DELETE, ownerPath, owner).statusCode.value())
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM push_deliveries", Int::class.java))
    }
}
