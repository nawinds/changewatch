package live.changewatch.server.config

import com.fasterxml.jackson.databind.ObjectMapper
import live.changewatch.monitoring.adapter.googlesheets.GoogleSheetsFetcher
import live.changewatch.monitoring.adapter.jdbc.JdbcMonitoringUnitOfWork
import live.changewatch.monitoring.application.CheckService
import live.changewatch.monitoring.application.MonitorService
import live.changewatch.monitoring.application.SourceService
import live.changewatch.monitoring.application.port.MonitoringUnitOfWork
import live.changewatch.monitoring.application.port.SheetFetcher
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.context.annotation.Bean
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.scheduling.annotation.EnableScheduling
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.time.Clock

@SpringBootApplication(proxyBeanMethods = false, scanBasePackages = ["live.changewatch.server"])
@EnableScheduling
class Application {
    @Bean
    fun clock(): Clock = Clock.systemUTC()

    @Bean
    fun monitoringUnitOfWork(
        jdbc: JdbcTemplate,
        manager: PlatformTransactionManager,
        json: ObjectMapper,
    ): MonitoringUnitOfWork = JdbcMonitoringUnitOfWork(jdbc, TransactionTemplate(manager).apply { timeout = 25 }, json)

    @Bean
    fun fetcher(): SheetFetcher = GoogleSheetsFetcher()

    @Bean
    fun sources(
        uow: MonitoringUnitOfWork,
        clock: Clock,
    ) = SourceService(uow, clock)

    @Bean
    fun monitors(uow: MonitoringUnitOfWork) = MonitorService(uow)

    @Bean
    fun checks(
        uow: MonitoringUnitOfWork,
        fetcher: SheetFetcher,
        clock: Clock,
    ) = CheckService(uow, fetcher, clock)
}

fun main(args: Array<String>) {
    runApplication<Application>(*args)
}
