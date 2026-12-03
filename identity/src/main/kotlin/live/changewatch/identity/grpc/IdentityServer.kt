package live.changewatch.identity.grpc

import io.grpc.Server
import java.util.concurrent.TimeUnit

class IdentityServer(
    private val server: Server,
) : AutoCloseable {
    val port: Int get() = server.port

    fun awaitTermination() = server.awaitTermination()

    override fun close() {
        server.shutdown()
        try {
            if (!server.awaitTermination(10, TimeUnit.SECONDS)) {
                server.shutdownNow().awaitTermination(2, TimeUnit.SECONDS)
            }
        } catch (_: InterruptedException) {
            server.shutdownNow()
            Thread.currentThread().interrupt()
        }
    }
}
