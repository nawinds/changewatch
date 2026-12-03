package live.changewatch.server

import live.changewatch.server.config.Application
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.client.TestRestTemplate
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import kotlin.test.assertEquals

@SpringBootTest(
    classes = [Application::class],
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = [
        "changewatch.scheduler.enabled=false",
        "changewatch.outbox.scheduled=false",
        "changewatch.identity.port=1",
    ],
)
class IdentityUnavailableIntegrationTest {
    @Autowired
    private lateinit var http: TestRestTemplate

    @Test
    fun `protected REST API responds with 503 when identity cannot be reached`() {
        val headers = HttpHeaders().apply { setBearerAuth("a".repeat(43)) }
        val response = http.exchange("/api/v1/monitors", HttpMethod.GET, HttpEntity<Void>(headers), String::class.java)
        assertEquals(503, response.statusCode.value())
        assertEquals(null, response.headers.getFirst("WWW-Authenticate"))
    }

    companion object {
        @JvmStatic
        @DynamicPropertySource
        fun database(registry: DynamicPropertyRegistry) {
            val postgres = MonitoringIntegrationTestSupport.postgres
            registry.add("spring.datasource.url", postgres::getJdbcUrl)
            registry.add("spring.datasource.username", postgres::getUsername)
            registry.add("spring.datasource.password", postgres::getPassword)
        }
    }
}
