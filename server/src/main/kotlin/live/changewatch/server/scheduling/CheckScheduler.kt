package live.changewatch.server.scheduling

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import live.changewatch.monitoring.application.CheckService
import live.changewatch.monitoring.application.error.Conflict
import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.event.ContextClosedEvent
import org.springframework.context.event.EventListener
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.util.UUID
import java.util.concurrent.CancellationException

@Component
@ConditionalOnProperty(name = ["changewatch.scheduler.enabled"], havingValue = "true", matchIfMissing = true)
class CheckScheduler(
    private val checks: CheckService,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val workers = Dispatchers.IO.limitedParallelism(4)

    @Volatile
    private var stopping = false

    @EventListener(ContextClosedEvent::class)
    fun stopScheduling() {
        stopping = true
    }

    @Scheduled(fixedDelayString = "\${changewatch.scheduler.delay-ms:5000}")
    fun tick() {
        if (stopping) return
        try {
            val due = checks.due()
            runBlocking {
                due.forEach { id ->
                    launch(workers) {
                        if (!stopping) checkSource(id)
                    }
                }
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            log.error("scheduler_failed", error)
        }
    }

    private fun checkSource(id: UUID) {
        try {
            val result = checks.check(id)
            log.info("source_check sourceId={} changes={} monitorErrors={}", id, result.changes, result.monitorErrors)
        } catch (_: Conflict) {
            // A manual check or another instance already claimed the source.
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            log.warn("source_check_failed sourceId={} reason={}", id, error.message)
        }
    }
}
