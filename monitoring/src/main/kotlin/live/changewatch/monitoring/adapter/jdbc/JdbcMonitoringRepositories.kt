package live.changewatch.monitoring.adapter.jdbc

import com.fasterxml.jackson.databind.ObjectMapper
import live.changewatch.monitoring.application.port.ChangeRepository
import live.changewatch.monitoring.application.port.MonitorRepository
import live.changewatch.monitoring.application.port.MonitoringRepositories
import live.changewatch.monitoring.application.port.SourceRepository
import org.springframework.jdbc.core.JdbcTemplate

internal class JdbcMonitoringRepositories(
    jdbc: JdbcTemplate,
    json: ObjectMapper,
) : MonitoringRepositories {
    override val sources: SourceRepository = JdbcSourceRepository(jdbc)
    override val monitors: MonitorRepository = JdbcMonitorRepository(jdbc, json)
    override val changes: ChangeRepository = JdbcChangeRepository(jdbc)
}
