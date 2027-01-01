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

java.toolchain.languageVersion = JavaLanguageVersion.of(25)
base.archivesName = "$modId-neoforge-${libs.versions.minecraft.get()}"

repositories {
    maven("https://maven.squiddev.cc") { content { includeGroup("cc.tweaked") } }
    maven("https://maven.blamejared.com") { content { includeGroupByRegex("(mezz\\.jei|net\\.mezzdev).*") } }
    maven("https://api.modrinth.com/maven") { content { includeGroup("maven.modrinth") } }
}

val optionalMods = (findProperty("optionalMods") as String?)?.toBoolean() ?: true

dependencies {
    compileOnly(core)
    compileOnly(common)
    compileOnly(libs.jei.common.api)
    compileOnly(libs.jei.neoforge.api)
    compileOnly(libs.jade)
    compileOnly(libs.curios)
    compileOnly(libs.cc.tweaked.api)
    compileOnly(libs.ae2)
    compileOnly(libs.pipez)
    if (optionalMods) {
        runtimeOnly(libs.cc.tweaked.runtime)
        runtimeOnly(libs.jei.neoforge)
        runtimeOnly(libs.jei.config)
        runtimeOnly(libs.jade)
        runtimeOnly(libs.curios)
        runtimeOnly(libs.ae2)
        runtimeOnly(libs.guideme)
        runtimeOnly(libs.sophisticated.storage)
        runtimeOnly(libs.sophisticated.core)
        runtimeOnly(libs.pipez)
    }
}

// Plays a script in the game and saves pictures of it. Only the "shots" run sees it, so it never reaches the released jar.
val shots: SourceSet by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output + coreMain.output + commonMain.output
}

neoForge {
    version = libs.versions.neoforge.get()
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
            // The test server leaves out the dimensions of mods, so a data pack adds ours to its preset.
            programArguments.addAll("--packs", file("gametest/packs").absolutePath)
            if (hasProperty("soak")) systemProperty("siliconicsSoakMinutes", (findProperty("soak") as String).ifBlank { "2" })
            if (hasProperty("bases")) systemProperty("siliconicsBases", (findProperty("bases") as String).ifBlank { "10" })
            if (hasProperty("windows")) systemProperty("siliconicsWindows", (findProperty("windows") as String).ifBlank { "6" })
            if (hasProperty("team")) systemProperty("siliconicsTeam", (findProperty("team") as String).ifBlank { "10" })
            if (hasProperty("seed")) systemProperty("siliconicsSeed", findProperty("seed") as String)
            if (hasProperty("benchmark")) systemProperty("siliconics.benchmark", "true")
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
        "cc_version" to libs.versions.cc.tweaked.get(),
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
