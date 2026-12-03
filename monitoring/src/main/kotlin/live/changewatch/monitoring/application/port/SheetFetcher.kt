package live.changewatch.monitoring.application.port

import live.changewatch.monitoring.domain.sheet.Table
import live.changewatch.monitoring.domain.source.Source

fun interface SheetFetcher {
    fun fetch(source: Source): Table
}
