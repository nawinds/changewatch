package live.changewatch.server.http.identity

import jakarta.validation.Valid
import live.changewatch.server.auth.AuthenticatedAccountResolver
import live.changewatch.server.auth.IdentityClient
import live.changewatch.server.auth.IdentityFailure
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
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
    ): ResponseEntity<CredentialsResponse> {
        val login = request.login
        val password = request.password
        val credentials =
            when {
                login == null && password == null -> identity.register(request.name)
                login != null && password != null -> identity.registerWithPassword(request.name, login, password)
                else -> throw IdentityFailure(HttpStatus.BAD_REQUEST, "Login and password must be provided together")
            }
        return ResponseEntity.status(201).header("Cache-Control", "no-store").body(credentials)
    }

    @PostMapping("/auth/login")
    fun login(
        @Valid @RequestBody request: PasswordRequest,
    ): ResponseEntity<CredentialsResponse> =
        ResponseEntity.ok().header("Cache-Control", "no-store").body(identity.login(request.login, request.password))

    @PutMapping("/me/password")
    fun enablePassword(
        @RequestHeader("Authorization", required = false) authorization: String?,
        @Valid @RequestBody request: PasswordRequest,
    ): ResponseEntity<Void> {
        identity.enablePassword(accounts.requireToken(authorization), request.login, request.password)
        return ResponseEntity.noContent().build()
    }

    @GetMapping("/me")
    fun me(
        @RequestHeader("Authorization", required = false) authorization: String?,
    ): AccountResponse = accounts.requireAccount(authorization)
}
