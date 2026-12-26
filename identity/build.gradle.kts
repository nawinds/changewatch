plugins {
    kotlin("jvm")
    application
}

kotlin { jvmToolchain(25) }
application { mainClass = "live.changewatch.identity.grpc.IdentityApplicationKt" }

dependencies {
    implementation(project(":rpc"))
    implementation(platform("org.springframework.boot:spring-boot-dependencies:3.5.7"))
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.security:spring-security-crypto")
    implementation("org.flywaydb:flyway-core")
    implementation("org.flywaydb:flyway-database-postgresql")
    implementation("io.grpc:grpc-netty-shaded")
    runtimeOnly("org.postgresql:postgresql")
}
