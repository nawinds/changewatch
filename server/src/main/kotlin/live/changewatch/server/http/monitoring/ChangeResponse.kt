package live.changewatch.server.http.monitoring

import live.changewatch.monitoring.domain.change.Change
import java.time.Instant
import java.util.UUID

data class ChangeResponse(
    val id: UUID,
    val monitorId: UUID,
    val column: String,
    val oldValue: String?,
    val newValue: String?,
    val type: String,
    val matchesRule: Boolean,
    val detectedAt: Instant,
) {
    companion object {
        fun from(value: Change) =
            ChangeResponse(
                id = value.id,
                monitorId = value.monitorId,
                column = value.column,
                oldValue = value.oldValue,
                newValue = value.newValue,
                type = value.type.name,
                matchesRule = value.matchesRule,
                detectedAt = value.detectedAt,
            )
    }
}
