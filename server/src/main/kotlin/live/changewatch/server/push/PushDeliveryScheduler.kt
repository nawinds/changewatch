package live.changewatch.server.push

import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.io.IOException
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
import java.util.UUID

@Component
@ConditionalOnProperty(name = ["changewatch.push.enabled"], havingValue = "true")
class PushDeliveryScheduler(
    private val jdbc: JdbcTemplate,
    manager: PlatformTransactionManager,
    private val fcm: FcmSender,
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val transaction = TransactionTemplate(manager)

    @Scheduled(fixedDelay = 1_000)
    fun tick() {
        try {
            repeat(10) {
                if (Thread.currentThread().isInterrupted || transaction.execute { deliverNext() } != true) return
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        } catch (failure: Exception) {
            log.warn("push_queue_failed type={}", failure.javaClass.simpleName)
        }
    }

    private fun deliverNext(): Boolean {
        val job =
            jdbc
                .query(
                    """
                    SELECT d.installation_id, d.created_at, d.attempts, c.monitor_id, c.detected_at,
                           m.name AS monitor_name, i.firebase_installation_id
                    FROM push_deliveries d
                    JOIN changes c ON c.id = d.change_id
                    JOIN monitors m ON m.id = c.monitor_id
                    JOIN push_installations i ON i.id = d.installation_id
                    WHERE d.next_attempt_at <= now()
                    ORDER BY d.next_attempt_at
                    LIMIT 1 FOR UPDATE OF i SKIP LOCKED
                    """.trimIndent(),
                ) { row, _ ->
                    Delivery(
                        row.getObject("installation_id", UUID::class.java),
                        row.getObject("monitor_id", UUID::class.java),
                        row.getTimestamp("detected_at"),
                        row.getString("monitor_name"),
                        row.getString("firebase_installation_id"),
                        row.getTimestamp("created_at").toInstant().plus(Duration.ofDays(1)),
                        row.getInt("attempts"),
                    )
                }.singleOrNull() ?: return false

        val ttl = Duration.between(Instant.now(), job.expiresAt).seconds
        if (ttl <= 0) {
            remove(job)
            return true
        }
        // Each check saves all of a monitor's changes with the same timestamp.
        val changes =
            jdbc.query(
                """
                SELECT id, column_name FROM changes
                WHERE monitor_id = ? AND detected_at = ? AND matches_rule
                ORDER BY column_name, id
                """.trimIndent(),
                { row, _ -> row.getObject("id", UUID::class.java) to row.getString("column_name") },
                job.monitorId,
                job.detectedAt,
            )
        if (changes.isEmpty()) return true
        val columns = changes.map { it.second }.distinct()
        val result =
            try {
                fcm.send(
                    job.fid,
                    mapOf(
                        "version" to "1",
                        "kind" to "MONITOR_CHANGE",
                        "notificationId" to changes.first().first.toString(),
                        "installationId" to job.installationId.toString(),
                        "monitorId" to job.monitorId.toString(),
                        "monitorName" to job.monitorName,
                        "columns" to summarizeColumns(columns),
                    ),
                    ttl,
                )
            } catch (_: IOException) {
                FcmResult.Retry(0, null)
            }
        when (result) {
            FcmResult.Sent -> remove(job)
            FcmResult.Unregistered -> {
                jdbc.update(
                    "DELETE FROM push_installations WHERE id = ? AND firebase_installation_id = ?",
                    job.installationId,
                    job.fid,
                )
            }
            is FcmResult.Rejected -> {
                log.warn("push_rejected status={}", result.status)
                remove(job)
            }
            is FcmResult.Retry -> {
                log.warn("push_retry status={}", result.status)
                val backoff = 60L shl job.attempts.coerceAtMost(6)
                val next = maxOf(Instant.now().plusSeconds(backoff), result.retryAt ?: Instant.MIN)
                jdbc.update(
                    """
                    UPDATE push_deliveries SET attempts = attempts + 1, next_attempt_at = ?
                    WHERE installation_id = ? AND change_id IN (
                        SELECT id FROM changes WHERE monitor_id = ? AND detected_at = ?
                    )
                    """.trimIndent(),
                    Timestamp.from(minOf(next, job.expiresAt)),
                    job.installationId,
                    job.monitorId,
                    job.detectedAt,
                )
            }
        }
        return true
    }

    private fun remove(job: Delivery) {
        jdbc.update(
            """
            DELETE FROM push_deliveries
            WHERE installation_id = ? AND change_id IN (
                SELECT id FROM changes WHERE monitor_id = ? AND detected_at = ?
            )
            """.trimIndent(),
            job.installationId,
            job.monitorId,
            job.detectedAt,
        )
    }

    private data class Delivery(
        val installationId: UUID,
        val monitorId: UUID,
        val detectedAt: Timestamp,
        val monitorName: String,
        val fid: String,
        val expiresAt: Instant,
        val attempts: Int,
    )
}

// Keep whole column names and leave room for the rest of the 4 KiB FCM payload.
internal fun summarizeColumns(columns: List<String>): String {
    val summary = StringBuilder()
    columns.forEachIndexed { index, name ->
        val separator = if (index == 0) "" else ", "
        if (summary.length + separator.length + name.length > 400) {
            return summary
                .append(" (+")
                .append(columns.size - index)
                .append(')')
                .toString()
        }
        summary.append(separator).append(name)
    }
    return summary.toString()
}
