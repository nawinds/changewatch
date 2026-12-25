package live.changewatch.monitoring.application.port

import live.changewatch.monitoring.domain.source.Source
import java.time.Instant
import java.util.UUID

interface SourceRepository {
    fun createOrGet(source: Source): Source

    fun get(id: UUID): Source?

    fun lock(id: UUID): Source?

    fun due(
        now: Instant,
        limit: Int,
    ): List<UUID>

    fun success(
        id: UUID,
        checkedAt: Instant,
        nextCheck: Instant,
    )

    fun failure(
        id: UUID,
        error: String,
        nextCheck: Instant,
    )
}
