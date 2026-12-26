// Writes app/gradle.lockfile: every library that ends up in the release APK, with its exact version, for the
// security scan. The file is not committed, because the build itself does not use it.
//
//   ./gradlew --init-script .github/scripts/lock-shipped.init.gradle.kts \
//       :app:dependencies --configuration releaseRuntimeClasspath --write-locks
allprojects {
    configurations.matching { it.name == "releaseRuntimeClasspath" }.configureEach {
        resolutionStrategy.activateDependencyLocking()
    }
}
