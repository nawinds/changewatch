package live.changewatch.server.http.monitoring

import live.changewatch.monitoring.domain.source.Source
import java.time.Instant
import java.util.UUID

data class SourceResponse(
    val id: UUID,
    val spreadsheetId: String,
    val sheetId: Long,
    val intervalSeconds: Int,
    val nextCheckAt: Instant,
    val lastCheckedAt: Instant?,
    val lastError: String?,
) {
    companion object {
        fun from(value: Source) =
            SourceResponse(
                id = value.id,
                spreadsheetId = value.spreadsheetId,
                sheetId = value.sheetId,
                intervalSeconds = value.intervalSeconds,
                nextCheckAt = value.nextCheckAt,
                lastCheckedAt = value.lastCheckedAt,
                lastError = value.lastError,
            )
    }
}
