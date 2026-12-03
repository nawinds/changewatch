package live.changewatch.server.http.identity

import java.util.UUID

data class AccountResponse(
    val id: UUID,
    val name: String,
)
