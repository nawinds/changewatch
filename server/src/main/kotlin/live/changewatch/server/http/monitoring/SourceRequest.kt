package live.changewatch.server.http.monitoring

import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.PositiveOrZero

data class SourceRequest(
    @field:Pattern(regexp = "[A-Za-z0-9_-]{10,200}") val spreadsheetId: String,
    @field:PositiveOrZero val sheetId: Long = 0,
    @field:Min(30) @field:Max(86400) val intervalSeconds: Int = 60,
)
