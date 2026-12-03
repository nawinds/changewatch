package live.changewatch.monitoring.application.port

import live.changewatch.monitoring.domain.change.Change
import java.util.UUID

interface ChangeRepository {
    fun append(changes: List<Change>)

    fun history(
        monitor: UUID,
        limit: Int,
        offset: Int,
        matchedOnly: Boolean,
    ): List<Change>
}
