package live.changewatch.monitoring.application

import live.changewatch.monitoring.application.error.Conflict
import live.changewatch.monitoring.application.error.Missing
import live.changewatch.monitoring.application.error.UpstreamFailure
import live.changewatch.monitoring.application.port.MonitoringUnitOfWork
import live.changewatch.monitoring.application.port.SheetFetcher
import live.changewatch.monitoring.domain.InvalidInput
import live.changewatch.monitoring.domain.change.ChangeDetector
import java.time.Clock
import java.util.UUID

class CheckService(
    private val uow: MonitoringUnitOfWork,
    private val fetcher: SheetFetcher,
    private val clock: Clock,
) {
    fun due(): List<UUID> = uow.transaction { it.sources.due(clock.instant(), 20) }

    fun checkFor(
        owner: UUID,
        monitor: UUID,
    ): CheckResult {
        val source = uow.transaction { it.monitors.get(owner, monitor)?.sourceId ?: throw Missing() }
        return check(source)
    }

    fun check(id: UUID): CheckResult {
        val outcome =
            uow.transaction { repos ->
                val source = repos.sources.lock(id) ?: throw Missing("Source not found")
                val now = clock.instant()
                if (source.nextCheckAt > now) throw Conflict("Source is not due; retry after ${source.nextCheckAt}")
                val table =
                    try {
                        fetcher.fetch(source)
                    } catch (e: UpstreamFailure) {
                        repos.sources.failure(id, e.message ?: "Fetch failed", now.plusSeconds(source.intervalSeconds.toLong()))
                        return@transaction Result.failure<CheckResult>(e)
                    }
                val at = clock.instant()
                var changes = 0
                var errors = 0
                repos.monitors.forSource(id).forEach { monitor ->
                    val values =
                        try {
                            table.select(monitor)
                        } catch (e: InvalidInput) {
                            repos.monitors.update(monitor.copy(lastError = e.message))
                            errors++
                            return@forEach
                        }
                    val detected = ChangeDetector.detect(monitor, values, at)
                    repos.changes.append(detected)
                    repos.monitors.update(monitor.copy(initialized = true, values = values, lastError = null))
                    changes += detected.size
                }
                repos.sources.success(id, at, at.plusSeconds(source.intervalSeconds.toLong()))
                Result.success(CheckResult(id, at, changes, errors))
            }
        return outcome.getOrThrow()
    }
}
