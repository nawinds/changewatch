package live.changewatch.identity.grpc

import io.grpc.Server
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder
import live.changewatch.identity.adapter.jdbc.JdbcAccountRepository
import live.changewatch.identity.application.IdentityService
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization
import org.springframework.context.annotation.Bean
import org.springframework.jdbc.core.JdbcTemplate

@SpringBootApplication(proxyBeanMethods = false)
class IdentityApplication {
    @Bean
    @DependsOnDatabaseInitialization
    fun identityServer(
        jdbc: JdbcTemplate,
        @Value("\${changewatch.identity.port:9090}") port: Int,
    ): IdentityServer {
        val service = IdentityRpc(IdentityService(JdbcAccountRepository(jdbc)))
        val server: Server =
            NettyServerBuilder
                .forPort(port)
                .addService(service)
                .build()
                .start()
        return IdentityServer(server)
    }
}

fun main(args: Array<String>) {
    SpringApplicationBuilder(IdentityApplication::class.java)
        .properties("spring.config.name=identity")
        .run(*args)
        .getBean(IdentityServer::class.java)
        .awaitTermination()
}
