package live.changewatch.monitoring.application

import live.changewatch.monitoring.application.error.Missing
import live.changewatch.monitoring.application.port.MonitoringUnitOfWork
import live.changewatch.monitoring.domain.InvalidInput
import live.changewatch.monitoring.domain.monitor.Monitor
import live.changewatch.monitoring.domain.monitor.Rule
import java.util.UUID

class MonitorService(
    private val uow: MonitoringUnitOfWork,
) {
    fun create(
        owner: UUID,
        source: UUID,
        name: String,
        key: String,
        value: String,
        columns: List<String>,
        rule: Rule,
    ): Monitor {
        if (listOf(name, key, value).any { it.isBlank() || it.length > 200 }) {
            throw InvalidInput("name, rowKey, rowValue must contain 1..200 characters")
        }
        val invalidColumnNames = columns.any { it.isBlank() || it.length > 200 || it != it.trim() }
        if (columns.size !in 1..50 || columns.distinct().size != columns.size || invalidColumnNames) {
            throw InvalidInput("columns must contain 1..50 unique trimmed non-empty names")
        }
        val monitor = Monitor(UUID.randomUUID(), owner, source, name.trim(), key.trim(), value.trim(), columns, rule)
        return uow.transaction { repos ->
            repos.sources.lock(source) ?: throw Missing("Source not found")
            repos.monitors.create(monitor)
            monitor
        }
    }

    fun get(
        owner: UUID,
        id: UUID,
    ) = uow.transaction { it.monitors.get(owner, id) ?: throw Missing() }

    fun list(
        owner: UUID,
        limit: Int,
        offset: Int,
    ) = page(limit, offset) {
        uow.transaction { it.monitors.list(owner, limit, offset) }
    }

    fun active(
        owner: UUID,
        id: UUID,
        active: Boolean,
    ): Monitor =
        uow.transaction { repos ->
            val previous = repos.monitors.get(owner, id) ?: throw Missing()
            repos.sources.lock(previous.sourceId) ?: throw Missing()
            val current = repos.monitors.get(owner, id) ?: throw Missing()
            val updated = current.copy(active = active)
            repos.monitors.update(updated)
            updated
        }

    fun delete(
        owner: UUID,
        id: UUID,
    ) = uow.transaction { repos ->
        val monitor = repos.monitors.get(owner, id) ?: throw Missing()
        repos.sources.lock(monitor.sourceId) ?: throw Missing()
        if (!repos.monitors.delete(owner, id)) throw Missing()
        true
    }

    fun history(
        owner: UUID,
        id: UUID,
        limit: Int,
        offset: Int,
        matchedOnly: Boolean,
    ) = page(limit, offset) {
        uow.transaction { repos ->
            repos.monitors.get(owner, id) ?: throw Missing()
            repos.changes.history(id, limit, offset, matchedOnly)
        }
    }

    private fun <T> page(
        limit: Int,
        offset: Int,
        block: () -> T,
    ): T {
        if (limit !in 1..100 || offset !in 0..1_000_000) throw InvalidInput("limit must be 1..100; offset 0..1000000")
        return block()
    }
}
