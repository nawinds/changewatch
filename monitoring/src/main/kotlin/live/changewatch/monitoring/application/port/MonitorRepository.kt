package live.changewatch.monitoring.application.port

import live.changewatch.monitoring.domain.monitor.Monitor
import java.util.UUID

interface MonitorRepository {
    fun create(monitor: Monitor)

    fun get(
        owner: UUID,
        id: UUID,
    ): Monitor?

    fun list(
        owner: UUID,
        limit: Int,
        offset: Int,
    ): List<Monitor>

    fun forSource(source: UUID): List<Monitor>

    fun update(monitor: Monitor)

    fun delete(
        owner: UUID,
        id: UUID,
    ): Boolean
}
