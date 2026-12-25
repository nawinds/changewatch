package live.changewatch.server.http.monitoring

import live.changewatch.monitoring.application.CheckResult
import java.time.Instant
import java.util.UUID

data class CheckResponse(
    val sourceId: UUID,
    val checkedAt: Instant,
    val changes: Int,
    val monitorErrors: Int,
) {
    companion object {
        fun from(value: CheckResult) =
            CheckResponse(
                sourceId = value.sourceId,
                checkedAt = value.checkedAt,
                changes = value.changes,
                monitorErrors = value.monitorErrors,
            )
    }
}
