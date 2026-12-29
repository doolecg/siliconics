import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import com.gtnewhorizons.retrofuturagradle.mcp.ReobfuscatedJar
import com.gtnewhorizons.retrofuturagradle.minecraft.RunMinecraftTask
import xyz.wagyourtail.jvmdg.gradle.task.DowngradeJar
import xyz.wagyourtail.jvmdg.gradle.task.ShadeJar

plugins {
    `java-library`
    alias(libs.plugins.rfg)
    alias(libs.plugins.jvmdowngrader)
    alias(libs.plugins.shadow)
}

val modId = property("mod_id") as String
evaluationDependsOn(":core")
val coreMain = project(":core").extensions.getByType<SourceSetContainer>()["main"]

base.archivesName = "$modId-forge-${libs.versions.minecraft.get()}"

// The game itself is compiled and started with Java 8. Our own sources are Java 21 and are turned into Java 8 classes below.
java.toolchain {
    languageVersion = JavaLanguageVersion.of(8)
    vendor = JvmVendorSpec.AZUL
}
tasks.compileJava {
    javaCompiler = javaToolchains.compilerFor { languageVersion = JavaLanguageVersion.of(21) }
    options.release = 21
}

minecraft {
    mcVersion = libs.versions.minecraft.get()
    mcpMappingChannel = "stable"
    mcpMappingVersion = libs.versions.mappings.get()
    username = "Developer"
}

repositories {
    mavenCentral()
    maven("https://libraries.minecraft.net") { content { includeGroup("com.mojang") } }
    maven("https://maven.blamejared.com") { content { includeGroup("mezz.jei") } }
    maven("https://maven.squiddev.cc") { content { includeGroup("org.squiddev") } }
    maven("https://api.modrinth.com/maven") { content { includeGroup("maven.modrinth") } }
    maven("https://www.cursemaven.com") { content { includeGroup("curse.maven") } }
}

// Libraries that newer versions of the game bring along. They go into the jar under names of our own, as other mods may carry them too.
val bundled = configurations.create("bundled") { isTransitive = false }
// Mods that ours works with when they are there. None of them is needed.
val others = configurations.create("others") { isTransitive = false }
configurations.compileOnly { extendsFrom(bundled, others) }

dependencies {
    compileOnly(project(":core"))
    compileOnly(libs.jspecify)
    // Its parts used here have no names of the game in them.
    compileOnly(libs.crafttweaker) { isTransitive = false }
    bundled(libs.datafixerupper)
    bundled(libs.brigadier)
    bundled(libs.joml)
    for (mod in libs.bundles.others.get()) others(rfg.deobf("${mod.module}:${mod.versionConstraint}"))
}

sourceSets.main {
    java.srcDir(rootProject.file("common/src/main/java"))
    resources.srcDirs(rootProject.file("common/src/main/resources"), rootProject.file("common/src/generated/resources"))
}

// Tools for development: the screenshot player and the game tests. They only go into the jar that the run tasks start.
val dev = sourceSets.create("dev") {
    compileClasspath += sourceSets.main.get().output + sourceSets.main.get().compileClasspath
}
tasks.named<JavaCompile>(dev.compileJavaTaskName) {
    javaCompiler = javaToolchains.compilerFor { languageVersion = JavaLanguageVersion.of(21) }
    options.release = 21
}

tasks.processResources {
    // Textures live at the root.
    val textures = "assets/$modId/textures"
    from(rootProject.file("textures/block")) { into("$textures/block") }
    from(rootProject.file("textures/part")) { into("$textures/block/part") }
    from(rootProject.file("textures/item")) { into("$textures/item") }
    from(rootProject.file("textures/gui")) { into("$textures/gui") }
    // The game finds armour layers by material name under models/armor.
    from(rootProject.file("textures/entity/clean_suit.png")) { into("$textures/models/armor"); rename { "clean_suit_layer_1.png" } }
    from(rootProject.file("textures/entity/clean_suit_leggings.png")) { into("$textures/models/armor"); rename { "clean_suit_layer_2.png" } }
    val values = mapOf("mod_id" to modId, "mod_name" to project.property("mod_name"), "mod_version" to project.property("mod_version"),
        "minecraft_version" to libs.versions.minecraft.get())
    inputs.properties(values)
    filesMatching(listOf("mcmod.info", "version.properties")) { expand(values) }
}

fun ShadowJar.everything(name: String) {
    from(coreMain.output)
    from(rootProject.file("LICENSE")) { rename { "LICENSE_$modId" } }
    configurations = listOf(bundled)
    archiveClassifier = name
    minimize()
    exclude("META-INF/maven/**", "META-INF/versions/**", "META-INF/LICENSE*", "META-INF/NOTICE*", "**/module-info.class")
    for (library in listOf("com.mojang.serialization", "com.mojang.datafixers", "com.mojang.brigadier", "org.joml")) relocate(library, "dev.siliconics.shadow.${library.substringAfterLast('.')}")
}
fun DowngradeJar.toJava8(from: TaskProvider<ShadowJar>, name: String) {
    inputFile = from.flatMap { it.archiveFile }
    downgradeTo = JavaVersion.VERSION_1_8
    archiveClassifier = name
}
fun ShadeJar.withCalls(name: String) {
    downgradeTo = JavaVersion.VERSION_1_8
    shadePath = "dev/siliconics/shadow/"
    archiveClassifier = name
}

// shadowJar (Java 21, readable names, with core and the libraries) -> downgradeJar (Java 8) -> shadeDowngradedApi (with the library calls Java 8 lacks) -> reobfJar (released)
val fullJar = tasks.named<ShadowJar>("shadowJar") { everything("dev-full") }
tasks.named<DowngradeJar>("downgradeJar") { toJava8(fullJar, "dev-java8") }
val java8Jar = tasks.named<ShadeJar>("shadeDowngradedApi") { withCalls("dev-shaded") }
tasks.named<ReobfuscatedJar>("reobfJar") {
    dependsOn(java8Jar)
    inputJar = java8Jar.flatMap { it.archiveFile }
}

// The same steps once more with the tools for development in it. The libraries were renamed, so the tools have to go through with the mod.
val toolsFull = tasks.register<ShadowJar>("toolsFull") { from(sourceSets.main.get().output, dev.output); everything("tools-full") }
val toolsJava8 = tasks.register<DowngradeJar>("toolsJava8") { toJava8(toolsFull, "tools-java8"); classpath = tasks.named<DowngradeJar>("downgradeJar").get().classpath }
val toolsJar = tasks.register<ShadeJar>("toolsJar") { inputFile = toolsJava8.flatMap { it.archiveFile }; withCalls("tools") }

val devJar = tasks.jar.flatMap { it.archiveFile }
tasks.withType<RunMinecraftTask>().configureEach {
    val client = name.contains("Client")
    val script = providers.gradleProperty("shots").orNull
    dependsOn(toolsJar)
    workingDir = rootProject.file(if (client) "run/client-1.12.2" else "run/server-1.12.2")
    val unchanged = classpath
    classpath = files(toolsJar.flatMap { it.archiveFile }) + unchanged.filter { it != devJar.get().asFile }
    // -Pmods starts the game together with them.
    if (providers.gradleProperty("mods").isPresent) classpath += others
    // -Ptests, or -Ptests=<pattern>, runs the tests inside the game in a world of their own and stops the server.
    val tests = providers.gradleProperty("tests").orNull
    if (!client && tests != null) {
        val place = rootProject.file("run/tests-1.12.2")
        workingDir = place
        systemProperty("siliconics.tests", tests.ifEmpty { "." })
        doFirst {
            place.resolve("world").deleteRecursively()
            place.mkdirs()
            place.resolve("eula.txt").writeText("eula=true")
            // The street of examples stands at the bottom, and every other test on the layer in the middle.
            place.resolve("server.properties").writeText(listOf("server-ip=127.0.0.1", "server-port=25688", "online-mode=false", "max-tick-time=-1", "level-type=FLAT",
                "generator-settings=3;4*minecraft:stone,60*minecraft:air,minecraft:stone;127;", "level-seed=1", "generate-structures=false", "view-distance=3", "spawn-monsters=false", "difficulty=2",
                "snooper-enabled=false", "enable-command-block=true", "max-players=500").joinToString("\n"))
        }
    }
    // -Pshots=<file> plays a script and takes its pictures.
    if (client && script != null) {
        systemProperty("shots", rootProject.file(script).absolutePath)
        extraArgs.set(listOf("--width", "1920", "--height", "1080"))
    }
}
