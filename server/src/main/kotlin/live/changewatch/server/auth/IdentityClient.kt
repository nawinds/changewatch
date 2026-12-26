package live.changewatch.server.auth

import io.grpc.ManagedChannel
import io.grpc.Status
import io.grpc.StatusRuntimeException
import io.grpc.netty.shaded.io.grpc.netty.NettyChannelBuilder
import live.changewatch.rpc.identity.AuthenticateRequest
import live.changewatch.rpc.identity.Credentials
import live.changewatch.rpc.identity.EnablePasswordRequest
import live.changewatch.rpc.identity.IdentityGrpc
import live.changewatch.rpc.identity.PasswordLogin
import live.changewatch.rpc.identity.PasswordRegistration
import live.changewatch.rpc.identity.RegisterRequest
import live.changewatch.server.http.identity.AccountResponse
import live.changewatch.server.http.identity.CredentialsResponse
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import java.util.UUID
import java.util.concurrent.TimeUnit

@Component
class IdentityClient(
    @Value("\${changewatch.identity.host:localhost}") host: String,
    @Value("\${changewatch.identity.port:9090}") port: Int,
    @Value("\${changewatch.identity.deadline-ms:2000}") private val deadlineMs: Long,
) : AutoCloseable {
    private val channel: ManagedChannel =
        NettyChannelBuilder
            .forAddress(host, port)
            .usePlaintext()
            .defaultServiceConfig(
                mapOf(
                    "methodConfig" to
                        listOf(
                            mapOf(
                                "name" to listOf(mapOf("service" to IdentityGrpc.SERVICE_NAME, "method" to "Authenticate")),
                                "retryPolicy" to
                                    mapOf(
                                        "maxAttempts" to 3.0,
                                        "initialBackoff" to "0.1s",
                                        "maxBackoff" to "0.3s",
                                        "backoffMultiplier" to 2.0,
                                        "retryableStatusCodes" to listOf("UNAVAILABLE"),
                                    ),
                            ),
                        ),
                ),
            ).build()

    private val stub = IdentityGrpc.newBlockingStub(channel)

    fun register(name: String): CredentialsResponse =
        call { client ->
            client.register(RegisterRequest.newBuilder().setName(name).build()).toResponse()
        }

    fun registerWithPassword(
        name: String,
        login: String,
        password: String,
    ): CredentialsResponse =
        call(passwordRequest = true) { client ->
            val request = PasswordRegistration.newBuilder().setName(name).setCredentials(passwordLogin(login, password))
            client.registerWithPassword(request.build()).toResponse()
        }

    fun login(
        login: String,
        password: String,
    ): CredentialsResponse =
        call(passwordRequest = true, unauthorized = "Invalid login or password") { client ->
            client.login(passwordLogin(login, password)).toResponse()
        }

    fun enablePassword(
        token: String,
        login: String,
        password: String,
    ) {
        call(passwordRequest = true) { client ->
            val request = EnablePasswordRequest.newBuilder().setToken(token).setCredentials(passwordLogin(login, password))
            client.enablePassword(request.build())
        }
    }

    fun authenticate(token: String): AccountResponse =
        call { client ->
            val account = client.authenticate(AuthenticateRequest.newBuilder().setToken(token).build())
            AccountResponse(UUID.fromString(account.id), account.name)
        }

    private fun passwordLogin(
        login: String,
        password: String,
    ): PasswordLogin =
        PasswordLogin
            .newBuilder()
            .setLogin(login)
            .setPassword(password)
            .build()

    private fun Credentials.toResponse() =
        CredentialsResponse(AccountResponse(UUID.fromString(account.id), account.name), token, expiresAt.ifEmpty { null })

    private fun <T> call(
        passwordRequest: Boolean = false,
        unauthorized: String = "Invalid or missing bearer token",
        action: (IdentityGrpc.IdentityBlockingStub) -> T,
    ): T {
        try {
            val timeout = if (passwordRequest) maxOf(deadlineMs, 10_000) else deadlineMs
            return action(stub.withDeadlineAfter(timeout, TimeUnit.MILLISECONDS))
        } catch (error: StatusRuntimeException) {
            val (status, detail) =
                when (error.status.code) {
                    Status.Code.INVALID_ARGUMENT -> HttpStatus.BAD_REQUEST to (error.status.description ?: "Invalid account data")
                    Status.Code.UNAUTHENTICATED -> HttpStatus.UNAUTHORIZED to unauthorized
                    Status.Code.ALREADY_EXISTS -> HttpStatus.CONFLICT to (error.status.description ?: "Account credentials conflict")
                    Status.Code.RESOURCE_EXHAUSTED -> HttpStatus.TOO_MANY_REQUESTS to "Too many concurrent password requests"
                    Status.Code.UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE to "Identity service is unavailable"
                    Status.Code.DEADLINE_EXCEEDED -> HttpStatus.GATEWAY_TIMEOUT to "Identity service timed out"
                    else -> HttpStatus.BAD_GATEWAY to "Identity service failed"
                }
            throw IdentityFailure(status, detail, error)
        }
    }

    override fun close() {
        channel.shutdown()
        try {
            if (!channel.awaitTermination(3, TimeUnit.SECONDS)) channel.shutdownNow()
        } catch (_: InterruptedException) {
            channel.shutdownNow()
            Thread.currentThread().interrupt()
        }
    }
}
