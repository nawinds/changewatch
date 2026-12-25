package live.changewatch.server

import live.changewatch.monitoring.application.CheckResult
import live.changewatch.monitoring.application.CheckService
import live.changewatch.monitoring.application.error.Conflict
import live.changewatch.monitoring.application.port.MonitorRepository
import live.changewatch.monitoring.application.port.MonitoringRepositories
import live.changewatch.monitoring.application.port.MonitoringUnitOfWork
import live.changewatch.monitoring.domain.monitor.Monitor
import live.changewatch.monitoring.domain.sheet.Table
import live.changewatch.server.scheduling.CheckScheduler
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpMethod
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class MonitoringCheckIntegrationTest : MonitoringIntegrationTestSupport() {
    @Autowired
    private lateinit var uow: MonitoringUnitOfWork

    @Autowired
    private lateinit var checks: CheckService

    @Test
    fun `scheduled checks can fetch two different sources concurrently`() {
        val token = register()
        monitor(token, source(token))
        val second =
            node(
                call(HttpMethod.POST, "/sources", token, mapOf("spreadsheetId" to "a_second_public_sheet")),
                200,
            )["id"].asText()
        monitor(token, second)
        val entered = CountDownLatch(2)
        val release = CountDownLatch(1)
        fetcher.entered = entered
        fetcher.release = release
        Executors.newSingleThreadExecutor().use { executor ->
            val tick = executor.submit { CheckScheduler(checks).tick() }
            try {
                assertTrue(entered.await(5, TimeUnit.SECONDS))
            } finally {
                release.countDown()
            }
            tick.get(5, TimeUnit.SECONDS)
        }
        assertEquals(2, fetcher.calls.get())
    }

    @Test
    fun `concurrent source checks fetch once and reject second transaction`() {
        val token = register()
        val source = source(token)
        val monitor = monitor(token, source)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        fetcher.entered = entered
        fetcher.release = release
        Executors.newSingleThreadExecutor().use { executor ->
            val first = executor.submit<CheckResult> { checks.check(UUID.fromString(source)) }
            try {
                assertTrue(entered.await(5, TimeUnit.SECONDS))
                assertFailsWith<Conflict> { checks.check(UUID.fromString(source)) }
                assertEquals(409, call(HttpMethod.POST, "/monitors/$monitor/check", token).statusCode.value())
                assertEquals(1, fetcher.calls.get())
            } finally {
                release.countDown()
            }
            assertEquals(0, first.get(5, TimeUnit.SECONDS).changes)
        }
    }

    @Test
    fun `paused monitors are not scheduled and resume compares with last saved baseline`() {
        val token = register()
        val source = source(token)
        val monitor = monitor(token, source)
        checks.check(UUID.fromString(source))
        node(call(HttpMethod.PATCH, "/monitors/$monitor", token, mapOf("active" to false)))
        clock.advance()
        assertTrue(checks.due().isEmpty())
        fetcher.table = Table(listOf("Student", "Lab 1"), listOf(listOf("Nikita", "8")))
        node(call(HttpMethod.PATCH, "/monitors/$monitor", token, mapOf("active" to true)))
        assertEquals(listOf(UUID.fromString(source)), checks.due())
        assertEquals(1, checks.check(UUID.fromString(source)).changes)
        assertEquals("8", history(token, monitor).single()["newValue"].asText())
    }

    @Test
    fun `history and baseline are rolled back together and retry creates one event`() {
        val token = register()
        val source = source(token)
        val monitor = monitor(token, source)
        checks.check(UUID.fromString(source))
        clock.advance()
        fetcher.table = Table(listOf("Student", "Lab 1"), listOf(listOf("Nikita", "8")))
        val failing =
            object : MonitoringUnitOfWork {
                override fun <T : Any> transaction(block: (MonitoringRepositories) -> T): T =
                    uow.transaction { repos ->
                        block(
                            object : MonitoringRepositories by repos {
                                override val monitors =
                                    object : MonitorRepository by repos.monitors {
                                        override fun update(monitor: Monitor) {
                                            repos.monitors.update(monitor)
                                            throw IllegalStateException("Injected failure after history and baseline writes")
                                        }
                                    }
                            },
                        )
                    }
            }
        assertFailsWith<IllegalStateException> { CheckService(failing, fetcher, clock).check(UUID.fromString(source)) }
        assertEquals(0, history(token, monitor).size())
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM change_outbox", Int::class.java))
        assertTrue(node(call(HttpMethod.GET, "/monitors/$monitor", token))["values"]["Lab 1"].isNull)
        assertEquals(1, checks.check(UUID.fromString(source)).changes)
        assertEquals(1, history(token, monitor).size())
        assertEquals("8", jdbc.queryForObject("SELECT payload->>'newValue' FROM change_outbox", String::class.java))
    }
}
