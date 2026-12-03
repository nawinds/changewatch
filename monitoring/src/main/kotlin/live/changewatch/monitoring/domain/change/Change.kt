package live.changewatch.monitoring.domain.change

import java.time.Instant
import java.util.UUID

data class Change(
    val id: UUID,
    val monitorId: UUID,
    val column: String,
    val oldValue: String?,
    val newValue: String?,
    val type: ChangeType,
    val matchesRule: Boolean,
    val detectedAt: Instant,
)
