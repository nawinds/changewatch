package live.changewatch.monitoring.adapter.jdbc

import live.changewatch.monitoring.application.error.Conflict
import live.changewatch.monitoring.application.port.SourceRepository
import live.changewatch.monitoring.domain.source.Source
import org.springframework.dao.CannotAcquireLockException
import org.springframework.dao.DataAccessException
import org.springframework.jdbc.core.JdbcTemplate
import java.sql.ResultSet
import java.sql.Timestamp
import java.time.Instant
import java.util.UUID

class JdbcSourceRepository(
    private val jdbc: JdbcTemplate,
) : SourceRepository {
    override fun createOrGet(source: Source): Source {
        jdbc.update(
            """INSERT INTO sources(id, spreadsheet_id, sheet_id, interval_seconds, next_check_at)
            VALUES (?, ?, ?, ?, ?) ON CONFLICT (spreadsheet_id, sheet_id) DO NOTHING""",
            source.id,
            source.spreadsheetId,
            source.sheetId,
            source.intervalSeconds,
            Timestamp.from(source.nextCheckAt),
        )
        return jdbc
            .query(
                "SELECT * FROM sources WHERE spreadsheet_id = ? AND sheet_id = ?",
                { rs, _ -> source(rs) },
                source.spreadsheetId,
                source.sheetId,
            ).single()
    }

    override fun get(id: UUID) = jdbc.query("SELECT * FROM sources WHERE id = ?", { rs, _ -> source(rs) }, id).firstOrNull()

    override fun lock(id: UUID): Source? =
        try {
            jdbc
                .query("SELECT * FROM sources WHERE id = ? FOR UPDATE NOWAIT", { rs, _ -> source(rs) }, id)
                .firstOrNull()
        } catch (e: DataAccessException) {
            val sqlState =
                generateSequence<Throwable>(e) { it.cause }
                    .filterIsInstance<java.sql.SQLException>()
                    .firstOrNull()
                    ?.sqlState
            if (e is CannotAcquireLockException || sqlState == "55P03") {
                throw Conflict("Source is busy; retry later")
            }
            throw e
        }

    override fun due(
        now: Instant,
        limit: Int,
    ): List<UUID> =
        jdbc.query(
            """
        SELECT s.id FROM sources s WHERE s.next_check_at <= ?
        AND EXISTS (SELECT 1 FROM monitors m WHERE m.source_id = s.id AND m.active)
        ORDER BY s.next_check_at, s.id LIMIT ?
    """,
            { rs, _ -> rs.uuid("id") },
            Timestamp.from(now),
            limit,
        )

    override fun success(
        id: UUID,
        checkedAt: Instant,
        nextCheck: Instant,
    ) {
        jdbc.update(
            """UPDATE sources SET last_checked_at = ?, next_check_at = ?,
            last_error = NULL WHERE id = ?""",
            Timestamp.from(checkedAt),
            Timestamp.from(nextCheck),
            id,
        )
    }

    override fun failure(
        id: UUID,
        error: String,
        nextCheck: Instant,
    ) {
        jdbc.update(
            "UPDATE sources SET last_error = ?, next_check_at = ? WHERE id = ?",
            error,
            Timestamp.from(nextCheck),
            id,
        )
    }

    private fun source(rs: ResultSet) =
        Source(
            rs.uuid("id"),
            rs.getString("spreadsheet_id"),
            rs.getLong("sheet_id"),
            rs.getInt("interval_seconds"),
            rs.instant("next_check_at")!!,
            rs.instant("last_checked_at"),
            rs.getString("last_error"),
        )
}
