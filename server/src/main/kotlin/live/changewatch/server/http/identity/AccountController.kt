package live.changewatch.server.http.identity

import jakarta.validation.Valid
import live.changewatch.server.auth.AuthenticatedAccountResolver
import live.changewatch.server.auth.IdentityClient
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1")
class AccountController(
    private val identity: IdentityClient,
    private val accounts: AuthenticatedAccountResolver,
) {
    @PostMapping("/accounts")
    fun register(
        @Valid @RequestBody request: RegisterRequest,
    ): ResponseEntity<CredentialsResponse> =
        ResponseEntity
            .status(201)
            .header("Cache-Control", "no-store")
            .body(identity.register(request.name))

    @GetMapping("/me")
    fun me(
        @RequestHeader("Authorization", required = false) authorization: String?,
    ): AccountResponse = accounts.requireAccount(authorization)
}
