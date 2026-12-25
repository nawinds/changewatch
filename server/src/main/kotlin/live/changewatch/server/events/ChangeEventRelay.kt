package live.changewatch.server.events

import org.apache.kafka.clients.producer.KafkaProducer
import org.apache.kafka.clients.producer.ProducerRecord
import org.apache.kafka.common.KafkaException
import org.apache.kafka.common.serialization.StringSerializer
import org.springframework.beans.factory.annotation.Value
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.time.Duration
import java.util.UUID
import java.util.concurrent.TimeUnit

@Component
class ChangeEventRelay(
    private val jdbc: JdbcTemplate,
    manager: PlatformTransactionManager,
    @Value("\${changewatch.outbox.bootstrap-servers:localhost:9092}") bootstrapServers: String,
    @Value("\${changewatch.outbox.topic:changewatch.changes.v1}") private val topic: String,
) : AutoCloseable {
    private val transaction = TransactionTemplate(manager).apply { timeout = 15 }
    private val producer =
        lazy {
            KafkaProducer(
                mapOf(
                    "bootstrap.servers" to bootstrapServers,
                    "enable.idempotence" to true,
                    "acks" to "all",
                    "max.block.ms" to 3_000,
                    "max.request.size" to 26_000_000,
                    "request.timeout.ms" to 2_500,
                    "delivery.timeout.ms" to 7_000,
                ),
                StringSerializer(),
                StringSerializer(),
            )
        }

    fun publishNext(): Boolean =
        transaction.execute {
            val event =
                jdbc
                    .query(
                        """
                        SELECT id, monitor_id, payload FROM change_outbox
                        ORDER BY created_at, id LIMIT 1 FOR UPDATE SKIP LOCKED
                        """.trimIndent(),
                    ) { row, _ ->
                        OutboxEvent(row.getObject("id", UUID::class.java), row.getString("monitor_id"), row.getString("payload"))
                    }.singleOrNull() ?: return@execute false

            try {
                producer.value.send(ProducerRecord(topic, event.monitorId, event.payload)).get(8, TimeUnit.SECONDS)
            } catch (error: InterruptedException) {
                Thread.currentThread().interrupt()
                throw KafkaException("Kafka acknowledgement interrupted", error)
            }
            jdbc.update("DELETE FROM change_outbox WHERE id = ?", event.id)
            true
        } ?: false

    override fun close() {
        if (producer.isInitialized()) producer.value.close(Duration.ofSeconds(5))
    }

    private data class OutboxEvent(
        val id: UUID,
        val monitorId: String,
        val payload: String,
    )
}
