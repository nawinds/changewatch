package live.changewatch.monitoring.domain.source

import java.time.Instant
import java.util.UUID

data class Source(
    val id: UUID,
    val spreadsheetId: String,
    val sheetId: Long,
    val intervalSeconds: Int,
    val nextCheckAt: Instant,
    val lastCheckedAt: Instant?,
    val lastError: String?,
)
