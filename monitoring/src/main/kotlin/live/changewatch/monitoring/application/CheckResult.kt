package live.changewatch.monitoring.application

import java.time.Instant
import java.util.UUID

data class CheckResult(
    val sourceId: UUID,
    val checkedAt: Instant,
    val changes: Int,
    val monitorErrors: Int,
)
