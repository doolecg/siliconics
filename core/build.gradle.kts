plugins {
    `java-library`
}

java.toolchain.languageVersion = JavaLanguageVersion.of(17)

repositories { mavenCentral() }

dependencies {
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

// Minecraft 1.20.1 runs on Java 17, and core is shared with it.
tasks.withType<JavaCompile>().configureEach { options.release = 17 }

tasks.test {
    useJUnitPlatform()
    maxHeapSize = "2G"
}
