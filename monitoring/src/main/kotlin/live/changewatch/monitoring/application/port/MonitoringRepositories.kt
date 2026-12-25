package live.changewatch.monitoring.application.port

interface MonitoringRepositories {
    val sources: SourceRepository
    val monitors: MonitorRepository
    val changes: ChangeRepository
}
