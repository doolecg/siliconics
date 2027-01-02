import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

plugins {
    `java-library`
    alias(libs.plugins.moddev)
}

val modId = property("mod_id") as String
val core = project(":core")
val common = project(":common")
evaluationDependsOn(":core")
evaluationDependsOn(":common")
val coreMain = core.extensions.getByType<SourceSetContainer>()["main"]
val commonMain = common.extensions.getByType<SourceSetContainer>()["main"]

java.toolchain.languageVersion = JavaLanguageVersion.of(21)
base.archivesName = "$modId-neoforge-${libs.versions.minecraft.get()}"

repositories {
    mavenCentral { content { includeGroup("org.jspecify"); includeGroupByRegex("org\\.jetbrains.*") } }
    // GregTech, and the libraries it brings.
    maven("https://maven.gtceu.com") { content { includeGroupByRegex("com\\.gregtechceu.*|brachy.*") } }
    maven("https://maven.firstdark.dev/snapshots") { content { includeGroup("com.lowdragmc.ldlib") } }
    maven("https://mvn.devos.one/snapshots") { content { includeGroup("com.tterrag.registrate") } }
    maven("https://repo.repsy.io/mvn/toma/public") { content { includeGroup("dev.toma.configuration") } }
    maven("https://maven.blamejared.com") { content { includeGroupByRegex("(mezz\\.jei|net\\.mezzdev).*") } }
    maven("https://api.modrinth.com/maven") { content { includeGroup("maven.modrinth") } }
    maven("https://maven.squiddev.cc") { content { includeGroup("cc.tweaked") } }
    maven("https://maven.latvian.dev/releases") { content { includeGroupByRegex("dev\\.latvian.*") } }
    maven("https://maven.ftb.dev/releases") { content { includeGroup("dev.ftb.mods") } }
    maven("https://maven.architectury.dev") { content { includeGroup("dev.architectury") } }
}

// true: every other mod except GregTech. gregtech: that one too, with the KubeJS it was made for, as it stops the game beside a newer one.
// On a server GregTech 7.0.2 and that KubeJS stop each other, so there it goes without. false: none.
val optionalMods = (findProperty("optionalMods") as String?) ?: "true"
val gregTech = optionalMods == "gregtech"
val onServer = gradle.startParameter.taskNames.any { "Server" in it }

/**
 * GregTech 7.0.2 starts on no server: a few mixins for its windows and recipe viewers pull classes of the client in there (its issue
 * 4379). Our test servers get a copy without them. Nothing of it goes into our jar.
 */
val serverGregTech by tasks.registering {
    val released = configurations.detachedConfiguration(dependencies.create(libs.gtceu.get())).apply { isTransitive = false }
    val copy = layout.buildDirectory.file("gtceu-server/gtceu-${libs.versions.gtceu.get()}-server.jar")
    inputs.files(released)
    outputs.file(copy)
    doLast {
        val client = listOf("ldlib.DummyWorldMixin", "ldlib.TrackedDummyWorldMixin", "ldlib.ButtonWidgetMixin", "emi.FillRecipePacketMixin", "emi.FluidEmiStackMixin", "emi.EmiRenderHelperMixin",
                "jei.FluidHelperMixin", "jei.RecipeSlotBuilderMixin", "rei.InputSlotCrafterMixin", "rei.RecipeFinderMixin").joinToString("|") { Regex.escape(it) }
        val names = Regex("\\s*\"($client)\",?")
        fun without(jar: ByteArray): ByteArray {
            val out = ByteArrayOutputStream()
            ZipInputStream(jar.inputStream()).use { from ->
                ZipOutputStream(out).use { to ->
                    generateSequence { from.nextEntry }.forEach { entry ->
                        val bytes = from.readBytes()
                        to.putNextEntry(ZipEntry(entry.name))
                        to.write(when {
                            entry.name == "gtceu.mixins.json" || entry.name == "ldlib.mixins.json" -> bytes.decodeToString().replace(names, "").replace(Regex(",(\\s*])"), "$1").toByteArray()
                            "/ldlib-" in entry.name -> without(bytes)
                            else -> bytes
                        })
                    }
                }
            }
            return out.toByteArray()
        }
        copy.get().asFile.writeBytes(without(released.singleFile.readBytes()))
    }
}

dependencies {
    compileOnly(core)
    compileOnly(common)
    compileOnly(libs.jei.common.api)
    compileOnly(libs.jspecify)
    compileOnly(libs.jei.neoforge.api)
    compileOnly(libs.jade)
    compileOnly(libs.curios)
    compileOnly(libs.emi)
    compileOnly(libs.cc.tweaked.core.api)
    compileOnly(libs.cc.tweaked.api)
    compileOnly(libs.ae2)
    // KubeJS carries this library inside its jar; its published metadata names it again from a repository it does not list.
    compileOnly(libs.kubejs) { exclude(group = "com.github.rtyley") }
    compileOnly(libs.refined.storage)
    compileOnly(libs.mekanism)
    compileOnly(libs.pipe.connector)
    compileOnly(libs.framedblocks)
    compileOnly(libs.enderio)
    compileOnly(libs.create)
    compileOnly(libs.copycats)
    compileOnly(libs.pipez)
    // Its jar carries the libraries it needs, and not all of them can be had from a repository.
    compileOnly(libs.gtceu) { isTransitive = false }
    compileOnly(libs.registrate)
    compileOnly(libs.ldlib) { isTransitive = false }
    if (optionalMods != "false") {
        runtimeOnly(libs.refined.storage)
        runtimeOnly(libs.framedblocks)
        runtimeOnly(libs.enderio)
        runtimeOnly(libs.create)
        runtimeOnly(libs.copycats)
        runtimeOnly(libs.sophisticated.storage)
        runtimeOnly(libs.sophisticated.core)
        runtimeOnly(libs.pipez)
        runtimeOnly(libs.sable)
        runtimeOnly(libs.create.aeronautics)
        // EMI is also used on its own, and what then fails does not show while JEI is there.
        if (!hasProperty("withoutJei")) runtimeOnly(libs.jei.neoforge)
        runtimeOnly(libs.jade)
        runtimeOnly(libs.curios)
        runtimeOnly(libs.emi)
        runtimeOnly(libs.cc.tweaked)
        if (!gregTech || !onServer) runtimeOnly(if (gregTech) libs.old.kubejs else libs.kubejs) { exclude(group = "com.github.rtyley") }
        runtimeOnly(libs.ftb.quests)
        runtimeOnly(libs.ftb.library)
        runtimeOnly(libs.ftb.teams)
        runtimeOnly(libs.ae2)
        runtimeOnly(libs.guideme)
        runtimeOnly(libs.mekanism)
        runtimeOnly(libs.pipe.connector)
        if (gregTech) {
            if (onServer) runtimeOnly(files(serverGregTech)) else runtimeOnly(libs.gtceu) { isTransitive = false }
        }
    }
}

// Plays a script in the game and saves pictures of it. Only the "shots" run sees it, so it never reaches the released jar.
val shots: SourceSet by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output + coreMain.output + commonMain.output
}

neoForge {
    version = libs.versions.neoforge.get()
    parchment {
        minecraftVersion = libs.versions.parchment.minecraft.get()
        mappingsVersion = libs.versions.parchment.asProvider().get()
    }
    addModdingDependenciesTo(shots)
    val released = mods.create(modId) {
        sourceSet(sourceSets.main.get())
        sourceSet(coreMain)
        sourceSet(commonMain)
    }
    val shotsMod = mods.create("${modId}_shots") { sourceSet(shots) }
    runs {
        configureEach {
            loadedMods = setOf(released)
            systemProperty("neoforge.enabledGameTestNamespaces", modId)
            logLevel = org.slf4j.event.Level.INFO
        }
        create("client") {
            client()
            gameDirectory = rootProject.file("run/client")
        }
        create("shots") {
            client()
            gameDirectory = rootProject.file("run/shots")
            loadedMods = setOf(released, shotsMod)
            systemProperty("shots", rootProject.file((findProperty("shots") as String?) ?: "tools/shots/first.txt").path)
            systemProperty("shots.out", rootProject.file("run/shots").path)
            programArguments.addAll("--width", "1920", "--height", "1080")
        }
        create("server") {
            server()
            programArgument("--nogui")
            gameDirectory = rootProject.file("run/server")
        }
        create("gameTestServer") {
            type = "gameTestServer"
            gameDirectory = rootProject.file("run/gametest")
            // The test server takes its dimensions from the flat preset alone, so a data pack adds ours to it.
            systemProperty("siliconics.testPack", file("gametest/packs/pocket_dimension").absolutePath)
            if (hasProperty("soak")) systemProperty("siliconicsSoakMinutes", (findProperty("soak") as String).ifBlank { "2" })
            if (hasProperty("bases")) systemProperty("siliconicsBases", (findProperty("bases") as String).ifBlank { "10" })
            if (hasProperty("speed")) {
                systemProperty("siliconicsSpeed", (findProperty("speed") as String).ifBlank { "10" })
                systemProperty("siliconicsSpeedJfr", hasProperty("speedJfr").toString())
                systemProperty("siliconicsSpeedSmall", hasProperty("speedSmall").toString())
            }
            if (hasProperty("team")) systemProperty("siliconicsTeam", (findProperty("team") as String).ifBlank { "10" })
            if (hasProperty("windows")) systemProperty("siliconicsWindows", (findProperty("windows") as String).ifBlank { "6" })
            if (hasProperty("seed")) systemProperty("siliconicsSeed", findProperty("seed") as String)
            if (hasProperty("benchmark")) systemProperty("siliconics.benchmark", "true")
            if (hasProperty("only")) systemProperty("siliconicsOnly", findProperty("only") as String)
        }
    }
}

tasks.processResources {
    val values = mapOf(
        "mod_id" to modId,
        "mod_name" to project.property("mod_name"),
        "mod_version" to project.property("mod_version"),
        "neoforge_version" to libs.versions.neoforge.get(),
        "minecraft_version" to libs.versions.minecraft.get(),
    )
    inputs.properties(values)
    filesMatching("META-INF/neoforge.mods.toml") { expand(values) }
    from(rootProject.file("textures/gui/logo.png")) { rename { "siliconics_logo.png" } }
    from(rootProject.file("docs/store/logo.png")) { rename { "siliconics_icon.png" } }
}

tasks.jar {
    from(coreMain.output, commonMain.output)
    from(rootProject.file("LICENSE")) { rename { "LICENSE_$modId" } }
    // The game tests are only for this project.
    exclude("dev/siliconics/test/**")
    duplicatesStrategy = DuplicatesStrategy.FAIL
}

// The test server opens the world it left behind, and the tests count on a new one.
tasks.matching { it.name == "runGameTestServer" }.configureEach { doFirst { delete(rootProject.file("run/gametest/world")) } }
