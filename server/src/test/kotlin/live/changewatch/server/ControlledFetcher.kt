package live.changewatch.server

import live.changewatch.monitoring.application.error.UpstreamFailure
import live.changewatch.monitoring.application.port.SheetFetcher
import live.changewatch.monitoring.domain.sheet.Table
import live.changewatch.monitoring.domain.source.Source
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class ControlledFetcher : SheetFetcher {
    @Volatile
    var table = Table(listOf("Student", "Lab 1"), listOf(listOf("Nikita", "—")))

    @Volatile
    var failure: UpstreamFailure? = null

    @Volatile
    var entered: CountDownLatch? = null

    @Volatile
    var release: CountDownLatch? = null
    val calls = AtomicInteger()

    override fun fetch(source: Source): Table {
        calls.incrementAndGet()
        entered?.countDown()
        check(release?.await(10, TimeUnit.SECONDS) != false) { "Test fetch timed out" }
        failure?.let { throw it }
        return table
    }
}
