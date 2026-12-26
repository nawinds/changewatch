package live.changewatch.server.auth

import live.changewatch.server.http.identity.AccountResponse
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component

@Component
class AuthenticatedAccountResolver(
    private val identity: IdentityClient,
) {
    fun requireAccount(header: String?): AccountResponse = identity.authenticate(requireToken(header))

    fun requireToken(header: String?): String {
        if (header == null || !header.startsWith("Bearer ")) {
            throw IdentityFailure(HttpStatus.UNAUTHORIZED, "Invalid or missing bearer token")
        }
        return header.removePrefix("Bearer ")
    }
}
