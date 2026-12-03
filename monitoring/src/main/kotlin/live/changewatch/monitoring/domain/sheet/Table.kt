package live.changewatch.monitoring.domain.sheet

import live.changewatch.monitoring.domain.InvalidInput
import live.changewatch.monitoring.domain.monitor.Monitor

data class Table(
    val headers: List<String>,
    val rows: List<List<String>>,
) {
    fun select(monitor: Monitor): Map<String, String?> {
        val key = headers.indexOf(monitor.rowKey)
        if (key < 0 || !headers.containsAll(monitor.columns)) {
            throw InvalidInput("Row key or watched column missing in sheet")
        }
        val matching = rows.filter { it.getOrNull(key)?.trim() == monitor.rowValue }
        if (matching.size != 1) throw InvalidInput("Expected exactly one row for rowValue; found ${matching.size}")
        return monitor.columns.associateWith { column ->
            matching
                .single()
                .getOrNull(headers.indexOf(column))
                ?.trim()
                ?.takeUnless { it in setOf("", "—", "-") }
        }
    }
}
