plugins {
    alias(libs.plugins.moddev) apply false
}

subprojects {
    group = "dev.siliconics"
    version = property("mod_version") as String

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
    }
    tasks.withType<AbstractArchiveTask>().configureEach {
        isPreserveFileTimestamps = false
        isReproducibleFileOrder = true
    }
}

/** Fails the build when a module names a package it must not know about. */
abstract class CheckImports : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @get:Input
    abstract val forbidden: ListProperty<String>

    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun check() {
        val bad = sources.files.flatMap { file ->
            file.readLines().mapIndexedNotNull { i, line ->
                forbidden.get().firstOrNull { line.contains(it) }?.let { "${file.path}:${i + 1}: $it" }
            }
        }
        report.get().asFile.writeText(bad.joinToString("\n"))
        if (bad.isNotEmpty()) throw GradleException("Forbidden packages used:\n" + bad.joinToString("\n"))
    }
}

val loaders = listOf("net.neoforged", "net.fabricmc")
mapOf(
    "core" to loaders + listOf("net.minecraft", "com.mojang"),
    "common" to loaders,
    "neoforge" to listOf("dan200.computercraft", "import dev.siliconics.neoforge.compat.SiliconicsComputerCraft"),
).forEach { (name, packages) ->
    project(":$name") {
        val check = tasks.register<CheckImports>("checkImports") {
            group = "verification"
            description = "Checks that $name does not use a package it must not know about."
            sources.from(fileTree("src/main/java") {
                include("**/*.java")
                if (name == "neoforge") exclude("**/compat/**", "**/test/**")
            })
            forbidden.set(packages)
            report.set(layout.buildDirectory.file("checkImports.txt"))
        }
        afterEvaluate { tasks.named("check") { dependsOn(check) } }
    }
}
