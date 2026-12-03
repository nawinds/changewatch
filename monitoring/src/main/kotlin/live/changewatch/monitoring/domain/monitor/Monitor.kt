package live.changewatch.monitoring.domain.monitor

import java.util.UUID

data class Monitor(
    val id: UUID,
    val ownerId: UUID,
    val sourceId: UUID,
    val name: String,
    val rowKey: String,
    val rowValue: String,
    val columns: List<String>,
    val rule: Rule,
    val active: Boolean = true,
    val initialized: Boolean = false,
    val values: Map<String, String?> = emptyMap(),
    val lastError: String? = null,
)
