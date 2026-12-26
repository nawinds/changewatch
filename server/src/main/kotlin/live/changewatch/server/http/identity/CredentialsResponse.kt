package live.changewatch.server.http.identity

import com.fasterxml.jackson.annotation.JsonInclude

data class CredentialsResponse(
    val account: AccountResponse,
    val token: String,
    @get:JsonInclude(JsonInclude.Include.NON_NULL)
    val expiresAt: String? = null,
)
