package live.changewatch.monitoring.adapter.jdbc

import live.changewatch.monitoring.application.port.ChangeRepository
import live.changewatch.monitoring.domain.change.Change
import live.changewatch.monitoring.domain.change.ChangeType
import org.springframework.jdbc.core.JdbcTemplate
import java.sql.Timestamp
import java.util.UUID

class JdbcChangeRepository(
    private val jdbc: JdbcTemplate,
) : ChangeRepository {
    override fun append(changes: List<Change>) {
        changes.forEach { change ->
            jdbc.update(
                """INSERT INTO changes(id, monitor_id, column_name, old_value, new_value, type, matches_rule, detected_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)""",
                change.id,
                change.monitorId,
                change.column,
                change.oldValue,
                change.newValue,
                change.type.name,
                change.matchesRule,
                Timestamp.from(change.detectedAt),
            )
            if (change.matchesRule) {
                jdbc.update(
                    """
                    INSERT INTO change_outbox (id, monitor_id, payload)
                    SELECT c.id, c.monitor_id, jsonb_build_object(
                        'id', c.id, 'monitorId', c.monitor_id, 'ownerId', m.owner_id,
                        'column', c.column_name, 'oldValue', c.old_value, 'newValue', c.new_value,
                        'type', c.type, 'detectedAt', c.detected_at
                    )
                    FROM changes c JOIN monitors m ON m.id = c.monitor_id WHERE c.id = ?
                    """.trimIndent(),
                    change.id,
                )
            }
        }
    }

    override fun history(
        monitor: UUID,
        limit: Int,
        offset: Int,
        matchedOnly: Boolean,
    ): List<Change> =
        jdbc.query(
            """SELECT * FROM changes WHERE monitor_id = ? AND (NOT ? OR matches_rule)
            ORDER BY detected_at DESC, id DESC LIMIT ? OFFSET ?""",
            { rs, _ ->
                Change(
                    rs.uuid("id"),
                    rs.uuid("monitor_id"),
                    rs.getString("column_name"),
                    rs.getString("old_value"),
                    rs.getString("new_value"),
                    ChangeType.valueOf(rs.getString("type")),
                    rs.getBoolean("matches_rule"),
                    rs.instant("detected_at")!!,
                )
            },
            monitor,
            matchedOnly,
            limit,
            offset,
        )
}
