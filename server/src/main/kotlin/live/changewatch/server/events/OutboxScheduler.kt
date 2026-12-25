package live.changewatch.server.events

import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.event.ContextClosedEvent
import org.springframework.context.event.EventListener
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

@Component
@ConditionalOnProperty(name = ["changewatch.outbox.scheduled"], havingValue = "true", matchIfMissing = true)
class OutboxScheduler(
    private val relay: ChangeEventRelay,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Volatile
    private var stopping = false

    @EventListener(ContextClosedEvent::class)
    fun stopScheduling() {
        stopping = true
    }

    @Scheduled(fixedDelayString = "\${changewatch.outbox.delay-ms:1000}")
    fun tick() {
        try {
            // The next scheduled tick retries any row whose send or SQL transaction failed.
            repeat(10) {
                if (stopping || Thread.currentThread().isInterrupted || !relay.publishNext()) return
            }
        } catch (error: Exception) {
            if (!Thread.currentThread().isInterrupted) {
                log.warn("change_publish_failed reason={}", error.message)
            }
        }
    }
}
