package live.changewatch.monitoring.application

import live.changewatch.monitoring.application.error.Missing
import live.changewatch.monitoring.application.port.MonitoringUnitOfWork
import live.changewatch.monitoring.domain.InvalidInput
import live.changewatch.monitoring.domain.source.Source
import java.time.Clock
import java.util.UUID

class SourceService(
    private val uow: MonitoringUnitOfWork,
    private val clock: Clock,
) {
    fun get(id: UUID): Source = uow.transaction { it.sources.get(id) ?: throw Missing("Source not found") }

    fun createOrGet(
        spreadsheetId: String,
        sheetId: Long,
        interval: Int,
    ): Source {
        if (!spreadsheetId.matches(Regex("[A-Za-z0-9_-]{10,200}"))) throw InvalidInput("Invalid spreadsheetId")
        if (sheetId < 0) throw InvalidInput("sheetId must be non-negative")
        if (interval !in 30..86400) throw InvalidInput("intervalSeconds must be 30..86400")
        return uow.transaction {
            it.sources.createOrGet(
                Source(
                    UUID.randomUUID(),
                    spreadsheetId,
                    sheetId,
                    interval,
                    clock.instant(),
                    null,
                    null,
                ),
            )
        }
    }
}
