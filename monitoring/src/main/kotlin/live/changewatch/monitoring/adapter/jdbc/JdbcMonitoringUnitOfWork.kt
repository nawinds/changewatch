package live.changewatch.monitoring.adapter.jdbc

import com.fasterxml.jackson.databind.ObjectMapper
import live.changewatch.monitoring.application.port.MonitoringRepositories
import live.changewatch.monitoring.application.port.MonitoringUnitOfWork
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionTemplate

class JdbcMonitoringUnitOfWork(
    jdbc: JdbcTemplate,
    private val transactions: TransactionTemplate,
    json: ObjectMapper,
) : MonitoringUnitOfWork {
    private val repositories = JdbcMonitoringRepositories(jdbc, json)

    override fun <T : Any> transaction(block: (MonitoringRepositories) -> T): T = checkNotNull(transactions.execute { block(repositories) })
}
