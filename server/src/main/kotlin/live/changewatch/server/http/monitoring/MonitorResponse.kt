package live.changewatch.server.http.monitoring

import live.changewatch.monitoring.domain.monitor.Monitor
import java.util.UUID

data class MonitorResponse(
    val id: UUID,
    val ownerId: UUID,
    val sourceId: UUID,
    val name: String,
    val rowKey: String,
    val rowValue: String,
    val columns: List<String>,
    val rule: MonitorRule,
    val active: Boolean,
    val initialized: Boolean,
    val values: Map<String, String?>,
    val lastError: String?,
) {
    companion object {
        fun from(value: Monitor) =
            MonitorResponse(
                id = value.id,
                ownerId = value.ownerId,
                sourceId = value.sourceId,
                name = value.name,
                rowKey = value.rowKey,
                rowValue = value.rowValue,
                columns = value.columns,
                rule = MonitorRule.valueOf(value.rule.name),
                active = value.active,
                initialized = value.initialized,
                values = value.values,
                lastError = value.lastError,
            )
    }
}
