package live.changewatch.server

import io.grpc.Status
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder
import io.grpc.stub.StreamObserver
import live.changewatch.rpc.identity.Account
import live.changewatch.rpc.identity.AuthenticateRequest
import live.changewatch.rpc.identity.Credentials
import live.changewatch.rpc.identity.IdentityGrpc
import live.changewatch.rpc.identity.RegisterRequest
import live.changewatch.server.auth.IdentityClient
import live.changewatch.server.auth.IdentityFailure
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class IdentityClientTest {
    @Test
    fun `authentication retries temporary failures but registration does not`() {
        val authCalls = AtomicInteger()
        val registerCalls = AtomicInteger()
        val rpc =
            object : IdentityGrpc.IdentityImplBase() {
                override fun authenticate(
                    request: AuthenticateRequest,
                    observer: StreamObserver<Account>,
                ) {
                    if (authCalls.incrementAndGet() < 3) {
                        observer.onError(Status.UNAVAILABLE.asRuntimeException())
                    } else {
                        observer.onNext(
                            Account
                                .newBuilder()
                                .setId("1c08eebf-afc6-40ff-bdb1-828ed5e214a3")
                                .setName("Nikita")
                                .build(),
                        )
                        observer.onCompleted()
                    }
                }

                override fun register(
                    request: RegisterRequest,
                    observer: StreamObserver<Credentials>,
                ) {
                    registerCalls.incrementAndGet()
                    observer.onError(Status.UNAVAILABLE.asRuntimeException())
                }
            }
        withIdentity(rpc) { client ->
            assertEquals("Nikita", client.authenticate("test").name)
            assertEquals(3, authCalls.get())
            assertEquals(HttpStatus.SERVICE_UNAVAILABLE, assertFailsWith<IdentityFailure> { client.register("Nikita") }.status)
            assertEquals(1, registerCalls.get())
        }
    }

    @Test
    fun `an unresponsive identity call has a deadline`() {
        val rpc =
            object : IdentityGrpc.IdentityImplBase() {
                override fun authenticate(
                    request: AuthenticateRequest,
                    observer: StreamObserver<Account>,
                ) = Unit
            }
        withIdentity(rpc, deadlineMs = 500) { client ->
            assertEquals(HttpStatus.GATEWAY_TIMEOUT, assertFailsWith<IdentityFailure> { client.authenticate("test") }.status)
        }
    }

    private fun withIdentity(
        rpc: IdentityGrpc.IdentityImplBase,
        deadlineMs: Long = 2_000,
        action: (IdentityClient) -> Unit,
    ) {
        val server =
            NettyServerBuilder
                .forPort(0)
                .addService(rpc)
                .build()
                .start()
        try {
            IdentityClient("localhost", server.port, deadlineMs).use(action)
        } finally {
            server.shutdownNow().awaitTermination(3, TimeUnit.SECONDS)
        }
    }
}
