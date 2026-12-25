package live.changewatch.monitoring.adapter.jdbc

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import live.changewatch.monitoring.application.port.MonitorRepository
import live.changewatch.monitoring.domain.monitor.Monitor
import live.changewatch.monitoring.domain.monitor.Rule
import org.springframework.jdbc.core.JdbcTemplate
import java.sql.ResultSet
import java.util.UUID

class JdbcMonitorRepository(
    private val jdbc: JdbcTemplate,
    private val json: ObjectMapper,
) : MonitorRepository {
    override fun create(monitor: Monitor) {
        jdbc.update(
            """INSERT INTO monitors(id, owner_id, source_id, name, row_key, row_value, columns, rule)
            VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, ?)""",
            monitor.id,
            monitor.ownerId,
            monitor.sourceId,
            monitor.name,
            monitor.rowKey,
            monitor.rowValue,
            json.writeValueAsString(monitor.columns),
            monitor.rule.name,
        )
    }

    override fun get(
        owner: UUID,
        id: UUID,
    ) = jdbc
        .query(
            "SELECT * FROM monitors WHERE id = ? AND owner_id = ?",
            { rs, _ -> monitor(rs) },
            id,
            owner,
        ).firstOrNull()

    override fun list(
        owner: UUID,
        limit: Int,
        offset: Int,
    ): List<Monitor> =
        jdbc.query(
            "SELECT * FROM monitors WHERE owner_id = ? ORDER BY created_at, id LIMIT ? OFFSET ?",
            { rs, _ -> monitor(rs) },
            owner,
            limit,
            offset,
        )

    override fun forSource(source: UUID): List<Monitor> =
        jdbc.query(
            "SELECT * FROM monitors WHERE source_id = ? AND active ORDER BY id",
            { rs, _ -> monitor(rs) },
            source,
        )

    override fun update(monitor: Monitor) {
        jdbc.update(
            "UPDATE monitors SET active = ?, initialized = ?, values = ?::jsonb, last_error = ? WHERE id = ?",
            monitor.active,
            monitor.initialized,
            json.writeValueAsString(monitor.values),
            monitor.lastError,
            monitor.id,
        )
    }

    override fun delete(
        owner: UUID,
        id: UUID,
    ) = jdbc.update("DELETE FROM monitors WHERE id = ? AND owner_id = ?", id, owner) == 1

    private fun monitor(rs: ResultSet) =
        Monitor(
            rs.uuid("id"),
            rs.uuid("owner_id"),
            rs.uuid("source_id"),
            rs.getString("name"),
            rs.getString("row_key"),
            rs.getString("row_value"),
            json.readValue(rs.getString("columns")),
            Rule.valueOf(rs.getString("rule")),
            rs.getBoolean("active"),
            rs.getBoolean("initialized"),
            json.readValue(rs.getString("values")),
            rs.getString("last_error"),
        )
}
