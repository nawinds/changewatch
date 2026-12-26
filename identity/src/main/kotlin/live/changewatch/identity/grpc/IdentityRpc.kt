package live.changewatch.identity.grpc

import io.grpc.Status
import io.grpc.stub.StreamObserver
import live.changewatch.identity.application.IdentityService
import live.changewatch.identity.domain.Account
import live.changewatch.identity.domain.InvalidAccountName
import live.changewatch.identity.domain.InvalidPasswordLogin
import live.changewatch.identity.domain.PasswordLoginBusy
import live.changewatch.identity.domain.PasswordLoginConflict
import live.changewatch.identity.domain.Unauthenticated
import live.changewatch.rpc.identity.AuthenticateRequest
import live.changewatch.rpc.identity.Credentials
import live.changewatch.rpc.identity.EnablePasswordRequest
import live.changewatch.rpc.identity.IdentityGrpc
import live.changewatch.rpc.identity.PasswordLogin
import live.changewatch.rpc.identity.PasswordRegistration
import live.changewatch.rpc.identity.RegisterRequest
import org.slf4j.LoggerFactory
import org.springframework.dao.TransientDataAccessException
import org.springframework.jdbc.CannotGetJdbcConnectionException
import live.changewatch.identity.application.Credentials as IssuedCredentials
import live.changewatch.rpc.identity.Account as AccountMessage

internal class IdentityRpc(
    private val identity: IdentityService,
) : IdentityGrpc.IdentityImplBase() {
    private val log = LoggerFactory.getLogger(javaClass)

    override fun register(
        request: RegisterRequest,
        observer: StreamObserver<Credentials>,
    ) = reply(observer) {
        identity.register(request.name).toMessage()
    }

    override fun registerWithPassword(
        request: PasswordRegistration,
        observer: StreamObserver<Credentials>,
    ) = reply(observer) {
        identity.registerWithPassword(request.name, request.credentials.login, request.credentials.password).toMessage()
    }

    override fun login(
        request: PasswordLogin,
        observer: StreamObserver<Credentials>,
    ) = reply(observer) {
        identity.login(request.login, request.password).toMessage()
    }

    override fun enablePassword(
        request: EnablePasswordRequest,
        observer: StreamObserver<AccountMessage>,
    ) = reply(observer) {
        identity.enablePassword(request.token, request.credentials.login, request.credentials.password).toMessage()
    }

    override fun authenticate(
        request: AuthenticateRequest,
        observer: StreamObserver<AccountMessage>,
    ) = reply(observer) {
        identity.authenticate(request.token).toMessage()
    }

    private fun <T> reply(
        observer: StreamObserver<T>,
        action: () -> T,
    ) {
        val result =
            try {
                action()
            } catch (error: Exception) {
                val status =
                    when (error) {
                        is InvalidAccountName, is InvalidPasswordLogin -> Status.INVALID_ARGUMENT.withDescription(error.message)
                        is PasswordLoginConflict -> Status.ALREADY_EXISTS.withDescription(error.message)
                        is PasswordLoginBusy -> Status.RESOURCE_EXHAUSTED
                        is Unauthenticated -> Status.UNAUTHENTICATED
                        is TransientDataAccessException, is CannotGetJdbcConnectionException -> Status.UNAVAILABLE
                        else -> {
                            log.error("identity_request_failed", error)
                            Status.INTERNAL
                        }
                    }
                observer.onError(status.asRuntimeException())
                return
            }
        observer.onNext(result)
        observer.onCompleted()
    }

    private fun Account.toMessage() =
        AccountMessage
            .newBuilder()
            .setId(id.toString())
            .setName(name)
            .build()

    private fun IssuedCredentials.toMessage(): Credentials =
        Credentials
            .newBuilder()
            .setAccount(account.toMessage())
            .setToken(token)
            .apply { this@toMessage.expiresAt?.let { setExpiresAt(it.toString()) } }
            .build()
}
