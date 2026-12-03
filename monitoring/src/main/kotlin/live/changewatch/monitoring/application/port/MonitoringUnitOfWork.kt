package live.changewatch.monitoring.application.port

interface MonitoringUnitOfWork {
    fun <T : Any> transaction(block: (MonitoringRepositories) -> T): T
}
