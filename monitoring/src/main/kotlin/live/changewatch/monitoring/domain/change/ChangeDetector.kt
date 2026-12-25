package live.changewatch.monitoring.domain.change

import live.changewatch.monitoring.domain.monitor.Monitor
import live.changewatch.monitoring.domain.monitor.Rule
import java.time.Instant
import java.util.UUID

object ChangeDetector {
    fun detect(
        monitor: Monitor,
        values: Map<String, String?>,
        at: Instant,
    ): List<Change> {
        if (!monitor.initialized) return emptyList()
        return values.mapNotNull { (column, value) ->
            val old = monitor.values[column]
            if (old == value) return@mapNotNull null

            val type =
                when {
                    old == null -> ChangeType.VALUE_APPEARED
                    value == null -> ChangeType.VALUE_REMOVED
                    else -> ChangeType.VALUE_CHANGED
                }

            val oldNumber = old?.toBigDecimalOrNull()
            val newNumber = value?.toBigDecimalOrNull()

            val comparison =
                if (oldNumber != null && newNumber != null) {
                    newNumber.compareTo(oldNumber)
                } else {
                    null
                }

            val matches =
                when (monitor.rule) {
                    Rule.ANY_CHANGE -> true
                    Rule.VALUE_APPEARED -> type == ChangeType.VALUE_APPEARED
                    Rule.INCREASED -> comparison != null && comparison > 0
                    Rule.DECREASED -> comparison != null && comparison < 0
                }
            Change(UUID.randomUUID(), monitor.id, column, old, value, type, matches, at)
        }
    }
}
