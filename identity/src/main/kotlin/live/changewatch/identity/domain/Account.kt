package live.changewatch.identity.domain

import java.util.UUID

data class Account(
    val id: UUID,
    val name: String,
)
