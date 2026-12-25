package live.changewatch.server.http.identity

data class CredentialsResponse(
    val account: AccountResponse,
    val token: String,
)
