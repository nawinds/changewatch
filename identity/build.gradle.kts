plugins { kotlin("jvm") }
kotlin { jvmToolchain(25) }
dependencies {
    implementation(platform("org.springframework.boot:spring-boot-dependencies:3.5.7"))
    implementation("org.springframework:spring-jdbc")
}
