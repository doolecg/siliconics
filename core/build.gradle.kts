plugins {
    `java-library`
}

java.toolchain.languageVersion = JavaLanguageVersion.of(21)

repositories { mavenCentral() }

dependencies {
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

// Minecraft 1.21.1 runs on Java 21, and core is shared with it.
tasks.withType<JavaCompile>().configureEach { options.release = 21 }

tasks.test {
    useJUnitPlatform()
    maxHeapSize = "2G"
}
