package live.changewatch.server

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import live.changewatch.identity.grpc.IdentityApplication
import live.changewatch.identity.grpc.IdentityServer
import live.changewatch.monitoring.domain.sheet.Table
import live.changewatch.server.config.Application
import org.junit.jupiter.api.BeforeEach
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.client.TestRestTemplate
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.containers.PostgreSQLContainer
import java.time.Instant
import kotlin.test.assertEquals

@SpringBootTest(
    classes = [Application::class, MonitoringTestConfiguration::class],
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = ["changewatch.scheduler.enabled=false", "changewatch.outbox.scheduled=false"],
)
abstract class MonitoringIntegrationTestSupport {
    companion object {
        internal val postgres = PostgreSQLContainer<Nothing>("postgres:17.6-alpine").apply { start() }

        private val identity =
            SpringApplicationBuilder(IdentityApplication::class.java)
                .run(
                    "--spring.config.name=identity",
                    "--spring.datasource.url=${postgres.jdbcUrl}",
                    "--spring.datasource.username=${postgres.username}",
                    "--spring.datasource.password=${postgres.password}",
                    "--changewatch.identity.port=0",
                )

        @JvmStatic
        @DynamicPropertySource
        fun properties(registry: DynamicPropertyRegistry) {
            registry.add("spring.datasource.url", postgres::getJdbcUrl)
            registry.add("spring.datasource.username", postgres::getUsername)
            registry.add("spring.datasource.password", postgres::getPassword)
            registry.add("changewatch.identity.port") { identity.getBean(IdentityServer::class.java).port }
        }
    }

    @Autowired
    lateinit var http: TestRestTemplate

    @Autowired
    lateinit var json: ObjectMapper

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var clock: MutableClock

    @Autowired
    lateinit var fetcher: ControlledFetcher

    @BeforeEach
    fun reset() {
        jdbc.execute("TRUNCATE identity.accounts, sources, monitors, changes, change_outbox, push_installations CASCADE")
        clock.now = Instant.parse("2026-10-22T12:00:00Z")
        fetcher.table = Table(listOf("Student", "Lab 1"), listOf(listOf("Nikita", "—")))
        fetcher.failure = null
        fetcher.entered = null
        fetcher.release = null
        fetcher.calls.set(0)
    }

    protected fun call(
        method: HttpMethod,
        path: String,
        token: String? = null,
        body: Any? = null,
    ): ResponseEntity<String> {
        val headers =
            HttpHeaders().apply {
                contentType = MediaType.APPLICATION_JSON
                if (token != null) setBearerAuth(token)
            }
        return http.exchange("/api/v1$path", method, HttpEntity(body, headers), String::class.java)
    }

    protected fun node(
        response: ResponseEntity<String>,
        status: Int = 200,
    ): JsonNode {
        assertEquals(status, response.statusCode.value(), response.body)
        return json.readTree(response.body)
    }

    protected fun register(name: String = "Nikita") =
        node(call(HttpMethod.POST, "/accounts", body = mapOf("name" to name)), 201)["token"].asText()

    protected fun source(token: String) =
        node(
            call(
                HttpMethod.POST,
                "/sources",
                token,
                mapOf("spreadsheetId" to "a_public_sheet_identifier", "sheetId" to 0, "intervalSeconds" to 60),
            ),
        )["id"].asText()

    protected fun monitor(
        token: String,
        source: String,
        rule: String = "ANY_CHANGE",
        row: String = "Nikita",
    ) = node(
        call(
            HttpMethod.POST,
            "/monitors",
            token,
            mapOf(
                "sourceId" to source,
                "name" to "Labs",
                "rowKey" to "Student",
                "rowValue" to row,
                "columns" to listOf("Lab 1"),
                "rule" to rule,
            ),
        ),
        201,
    )["id"].asText()

    protected fun history(
        token: String,
        monitor: String,
        query: String = "",
    ) = node(call(HttpMethod.GET, "/monitors/$monitor/changes$query", token))
}
