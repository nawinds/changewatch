plugins {
    kotlin("jvm") version "2.4.20" apply false
    id("org.jlleitschuh.gradle.ktlint") version "13.1.0"
}

allprojects {
    apply(plugin = "org.jlleitschuh.gradle.ktlint")
    group = "live.changewatch"
    version = "1.0.0"
    repositories { mavenCentral() }
}
