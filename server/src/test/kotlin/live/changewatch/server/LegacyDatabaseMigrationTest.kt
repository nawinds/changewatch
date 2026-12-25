package live.changewatch.server

import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Test
import org.postgresql.ds.PGSimpleDataSource
import org.springframework.jdbc.core.JdbcTemplate
import org.testcontainers.containers.PostgreSQLContainer
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LegacyDatabaseMigrationTest {
    @Test
    fun `existing accounts and monitors survive service separation`() {
        PostgreSQLContainer<Nothing>("postgres:17.6-alpine").use { postgres ->
            postgres.start()
            val dataSource =
                PGSimpleDataSource().apply {
                    setURL(postgres.jdbcUrl)
                    user = postgres.username
                    password = postgres.password
                }
            Flyway
                .configure()
                .dataSource(dataSource)
                .target("1")
                .load()
                .migrate()
            val jdbc = JdbcTemplate(dataSource)
            val accountId = UUID.randomUUID()
            val sourceId = UUID.randomUUID()
            val monitorId = UUID.randomUUID()
            val hash = "a".repeat(64)
            jdbc.update("INSERT INTO accounts (id, name, token_hash) VALUES (?, 'Nikita', ?)", accountId, hash)
            jdbc.update(
                "INSERT INTO sources (id, spreadsheet_id, sheet_id, interval_seconds, next_check_at) VALUES (?, 'sheet', 0, 60, now())",
                sourceId,
            )
            jdbc.update(
                """
                INSERT INTO monitors (id, owner_id, source_id, name, row_key, row_value, columns, rule)
                VALUES (?, ?, ?, 'Labs', 'Student', 'Nikita', '["Lab 1"]', 'ANY_CHANGE')
                """.trimIndent(),
                monitorId,
                accountId,
                sourceId,
            )

            Flyway
                .configure()
                .dataSource(dataSource)
                .defaultSchema("identity")
                .locations("classpath:db/identity")
                .load()
                .migrate()
            Flyway
                .configure()
                .dataSource(dataSource)
                .load()
                .migrate()

            assertEquals(hash, jdbc.queryForObject("SELECT token_hash FROM identity.accounts WHERE id = ?", String::class.java, accountId))
            assertEquals(accountId, jdbc.queryForObject("SELECT owner_id FROM monitors WHERE id = ?", UUID::class.java, monitorId))
            assertNull(jdbc.queryForObject("SELECT to_regclass('public.accounts')::text", String::class.java))
        }
    }
}
