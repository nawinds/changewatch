package live.changewatch.server

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class MutableClock : Clock() {
    @Volatile
    var now: Instant = Instant.parse("2026-10-22T12:00:00Z")

    override fun instant() = now

    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId): Clock = this

    fun advance() {
        now = now.plusSeconds(61)
    }
}
