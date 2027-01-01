import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import java.util.Properties

plugins {
    id("net.voxelyn.mod") version "0.1.0"
}

val shared = Properties().apply { file("../gradle.properties").inputStream().use { stream -> load(stream) } }
version = shared.getProperty("mod_version")
group = "dev.siliconics"

repositories {
    // The API and the loader, from the dev kit and nowhere else.
    exclusiveContent {
        forRepository { maven { url = uri(providers.gradleProperty("voxelynKit").getOrElse("..") + "/repo") } }
        filter { includeGroupAndSubgroups("net.voxelyn") }
    }
    maven("https://maven.blamejared.com") { content { includeGroup("mezz.jei") } }
    maven("https://api.modrinth.com/maven") { content { includeGroup("maven.modrinth") } }
    maven("https://maven.fabricmc.net") { content { includeGroup("net.fabricmc.fabric-api") } }
}

// JEI, Jade and Fabric API run on Voxelyn as Fabric mods. None is needed to play.
dependencies {
    for (api in listOf("mezz.jei:jei-26.4.1-common-api:32.5.0.18", "mezz.jei:jei-26.4.1-fabric-api:32.5.0.18", "maven.modrinth:jade:cyoM09gp",
        "net.fabricmc.fabric-api:fabric-transfer-api-v1:8.0.41+d014d2f6ed", "net.fabricmc.fabric-api:fabric-loot-api-v3:4.0.20+d014d2f6ed",
        "net.fabricmc.fabric-api:fabric-api-base:2.2.0+d014d2f6ed")) compileOnly(api) { isTransitive = false }
    for (api in listOf("transfer-api-v1:8.0.41", "api-lookup-api-v1:2.0.32")) "gametestCompileOnly"("net.fabricmc.fabric-api:fabric-$api+d014d2f6ed") { isTransitive = false }
}

val tests = "dev/siliconics/test/**"
val root = file("..")
val pages = setOf("SiliconicsJei.java", "LithographyJei.java", "RecoveryJei.java", "CraftingTransfer.java", "ProcessingTransfer.java", "Transfer.java", "SiliconicsJade.java")

sourceSets.main {
    java.srcDirs("$root/core/src/main/java", "$root/common/src/main/java", "$root/neoforge/src/main/java")
    java.exclude(tests)
    // Voxelyn needs its own version of this one, which lies in this build.
    java.exclude { "/common/" in it.file.invariantSeparatorsPath && it.name == "UsedFirst.java" }
    // Of the NeoForge build only the pages for JEI and Jade, which are the same on every loader.
    java.exclude { !it.isDirectory && "/neoforge/src/main/java/" in it.file.invariantSeparatorsPath && it.name !in pages }
    resources.srcDirs("$root/common/src/main/resources", "$root/common/src/generated/resources")
}
sourceSets.named("gametest") {
    java.srcDir("$root/common/src/main/java")
    java.include(tests)
    // The test server takes its dimensions from this preset and not from mods.
    resources.srcDir("$root/neoforge/gametest/packs/pocket_dimension")
    resources.exclude("pack.mcmeta", "data/siliconics/tags/**")
}

// The tests add a block to one of our tags. Both files belong to the same mod here, so only one of them would be read.
tasks.named<ProcessResources>("processGametestResources") {
    val tag = "data/siliconics/tags/block/cover_with_data.json"
    val files = listOf(file("$root/common/src/generated/resources/$tag"), file("$root/neoforge/gametest/packs/pocket_dimension/$tag"))
    inputs.files(files)
    doLast {
        val values = files.flatMap { (JsonSlurper().parse(it) as Map<*, *>)["values"] as List<*> }
        destinationDir.resolve(tag).apply { parentFile.mkdirs() }.writeText(JsonOutput.toJson(mapOf("values" to values)))
    }
}

tasks.named<org.gradle.jvm.tasks.Jar>("gametestJar") { eachFile { if (path == "data/siliconics/tags/block/cover_with_data.json" && "/gametest/" !in file.invariantSeparatorsPath) exclude() } }

tasks.withType<JavaCompile>().configureEach { options.encoding = "UTF-8" }

/** Block states name their model type as Voxelyn wants it, the pieces of the large models are read by this build itself (MeshModel), and the names of settings are where its Mods menu looks for them. */
fun forVoxelyn(path: String, text: String): String {
    if ("/blockstates/" in path) return text.replace(Regex("\"type\"(\\s*:\\s*\"siliconics:)"), "\"voxelyn:type\"$1")
        .replace(Regex("\"model\"(\\s*:\\s*\"siliconics:block/whole/)"), "\"voxelyn:type\": \"siliconics:mesh\", \"mesh\"$1")
    if ("/lang/" !in path) return text
    @Suppress("UNCHECKED_CAST") val lines = LinkedHashMap(JsonSlurper().parseText(text) as Map<String, String>)
    lines.filterKeys { it.startsWith("siliconics.config.") }.forEach { (key, value) -> lines["config.siliconics." + key.removePrefix("siliconics.config.")] = value }
    return JsonOutput.toJson(lines)
}

tasks.processResources {
    duplicatesStrategy = DuplicatesStrategy.FAIL
    // Voxelyn reads the entries of a mod's own registry from the folder of its path alone, without the namespace before it.
    eachFile { if (path.startsWith("data/siliconics/siliconics/")) path = path.replaceFirst("siliconics/siliconics/", "siliconics/") }
    includeEmptyDirs = false
    val textures = "assets/siliconics/textures"
    from("$root/textures/block") { into("$textures/block") }
    from("$root/textures/part") { into("$textures/block/part") }
    from("$root/textures/item") { into("$textures/item") }
    from("$root/textures/gui") { into("$textures/gui") }
    from("$root/textures/entity/clean_suit.png") { into("$textures/entity/equipment/humanoid") }
    from("$root/textures/entity/clean_suit_leggings.png") {
        into("$textures/entity/equipment/humanoid_leggings")
        rename { "clean_suit.png" }
    }
    from("$root/docs/store/logo.png") { rename { "siliconics_icon.png" } }
    doLast {
        destinationDir.walk().filter { it.extension == "json" }.forEach {
            val path = it.invariantSeparatorsPath
            if ("/assets/siliconics/blockstates/" in path || "/assets/siliconics/lang/" in path) it.writeText(forVoxelyn(path, it.readText()))
        }
        // The mod Carry lifts a block with crouch and an empty hand, which our blocks use themselves, and does not ask who may rewire them.
        val blocks = destinationDir.resolve("assets/siliconics/blockstates").listFiles()!!.map { "siliconics:" + it.nameWithoutExtension }.sorted()
        destinationDir.resolve("data/carry/tags/block/deny.json").apply { parentFile.mkdirs() }.writeText(JsonOutput.toJson(mapOf("values" to blocks)))
    }
}
