plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    testImplementation(libs.junit)
}

tasks.test {
    // -Pelio.testAbroad: see app/build.gradle.kts
    if (project.hasProperty("elio.testAbroad")) {
        systemProperty("user.language", "de")
        systemProperty("user.country", "DE")
        systemProperty("user.timezone", "Asia/Kathmandu")
    }
}
