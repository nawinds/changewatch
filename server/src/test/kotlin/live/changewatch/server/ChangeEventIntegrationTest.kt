package live.changewatch.server

import live.changewatch.monitoring.domain.sheet.Table
import live.changewatch.server.events.ChangeEventRelay
import org.apache.kafka.clients.consumer.KafkaConsumer
import org.apache.kafka.common.serialization.StringDeserializer
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpMethod
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.transaction.PlatformTransactionManager
import org.testcontainers.kafka.KafkaContainer
import java.time.Duration
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFails

class ChangeEventIntegrationTest : MonitoringIntegrationTestSupport() {
    @Autowired
    private lateinit var relay: ChangeEventRelay

    @Autowired
    private lateinit var transactions: PlatformTransactionManager

    @Test
    fun `registered account observes a matching change through REST and Kafka`() {
        val token = register()
        val owner = node(call(HttpMethod.GET, "/me", token))["id"].asText()
        val monitor = monitor(token, source(token), "VALUE_APPEARED")
        val check = "/monitors/$monitor/check"
        node(call(HttpMethod.POST, check, token))
        assertEquals(false, relay.publishNext())

        clock.advance()
        fetcher.table = Table(listOf("Student", "Lab 1"), listOf(listOf("Nikita", "8")))
        assertEquals(1, node(call(HttpMethod.POST, check, token))["changes"].asInt())
        ChangeEventRelay(jdbc, transactions, "missing-kafka.invalid:9092", "changewatch.changes.v1").use { offlineRelay ->
            assertFails { offlineRelay.publishNext() }
        }
        assertEquals(1, history(token, monitor).size())
        assertEquals(true, relay.publishNext())
        assertEquals(false, relay.publishNext())

        clock.advance()
        fetcher.table = Table(listOf("Student", "Lab 1"), listOf(listOf("Nikita", "9")))
        node(call(HttpMethod.POST, check, token))
        assertEquals(false, relay.publishNext())

        val change = history(token, monitor, "?matchedOnly=true").single()
        val config =
            mapOf(
                "bootstrap.servers" to bootstrapServers,
                "group.id" to UUID.randomUUID().toString(),
                "auto.offset.reset" to "earliest",
                "enable.auto.commit" to "false",
            )
        KafkaConsumer(config, StringDeserializer(), StringDeserializer()).use { consumer ->
            consumer.subscribe(listOf("changewatch.changes.v1"))
            val deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos()
            val event =
                generateSequence {
                    if (System.nanoTime() < deadline) consumer.poll(Duration.ofMillis(500)) else null
                }.flatMap { it.asSequence() }.first { it.key() == monitor }
            val payload = json.readTree(event.value())
            assertEquals(change["id"].asText(), payload["id"].asText())
            assertEquals(owner, payload["ownerId"].asText())
            assertEquals("8", payload["newValue"].asText())
        }
    }

    companion object {
        private val kafka by lazy { KafkaContainer("apache/kafka:4.4.0").apply { start() } }

        private val bootstrapServers: String
            get() = System.getenv("TEST_KAFKA_BOOTSTRAP_SERVERS") ?: kafka.bootstrapServers

        @JvmStatic
        @DynamicPropertySource
        fun kafkaProperties(registry: DynamicPropertyRegistry) {
            registry.add("changewatch.outbox.bootstrap-servers") { bootstrapServers }
        }
    }
}
