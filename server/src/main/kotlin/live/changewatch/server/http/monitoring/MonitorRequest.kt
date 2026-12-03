package live.changewatch.server.http.monitoring

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.util.UUID

data class MonitorRequest(
    val sourceId: UUID,
    @field:NotBlank @field:Size(max = 200) val name: String,
    @field:NotBlank @field:Size(max = 200) val rowKey: String,
    @field:NotBlank @field:Size(max = 200) val rowValue: String,
    @field:Size(min = 1, max = 50) val columns: List<String>,
    val rule: MonitorRule = MonitorRule.ANY_CHANGE,
)
