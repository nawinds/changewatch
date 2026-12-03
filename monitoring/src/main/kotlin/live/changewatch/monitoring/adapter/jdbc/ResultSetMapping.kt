package live.changewatch.monitoring.adapter.jdbc

import java.sql.ResultSet
import java.time.Instant
import java.util.UUID

internal fun ResultSet.uuid(name: String) = getObject(name, UUID::class.java)

internal fun ResultSet.instant(name: String): Instant? = getTimestamp(name)?.toInstant()
