plugins {
    `java-library`
    alias(libs.plugins.legacyforge)
}

val modId = property("mod_id") as String
val core = project(":core")
val common = project(":common")
evaluationDependsOn(":core")
evaluationDependsOn(":common")
val coreMain = core.extensions.getByType<SourceSetContainer>()["main"]
val commonMain = common.extensions.getByType<SourceSetContainer>()["main"]

java.toolchain.languageVersion = JavaLanguageVersion.of(17)
base.archivesName = "$modId-forge-${libs.versions.minecraft.get()}"

repositories {
    mavenCentral { content { includeGroup("org.jspecify") } }
    maven("https://maven.blamejared.com") { content { includeGroupByRegex("(mezz\\.jei|net\\.mezzdev).*") } }
    maven("https://api.modrinth.com/maven") { content { includeGroup("maven.modrinth") } }
    // GregTech, and the libraries it brings.
    maven("https://maven.gtceu.com") { content { includeGroupByRegex("com\\.gregtechceu.*") } }
    maven("https://maven.firstdark.dev/snapshots") { content { includeGroup("com.lowdragmc.ldlib") } }
    maven("https://maven.tterrag.com") { content { includeGroup("com.tterrag.registrate") } }
}

val optionalMods = (findProperty("optionalMods") as String?)?.toBoolean() ?: true

// Plays a script in the game and saves pictures of it. Only the "shots" run sees it, so it never reaches the released jar.
val shots: SourceSet by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output + coreMain.output + commonMain.output
}

dependencies {
    compileOnly(core)
    compileOnly(common)
    "modCompileOnly"(libs.jei.common.api)
    compileOnly(libs.jspecify)
    "modCompileOnly"(libs.jei.forge.api)
    val others = listOf(libs.jade, libs.curios, libs.emi, libs.cc.tweaked, libs.kubejs, libs.ae2, libs.refined.storage, libs.mekanism,
            libs.pipe.connector, libs.framedblocks, libs.enderio, libs.create, libs.copycats, libs.pipez, libs.gtceu)
    others.forEach { "modCompileOnly"(it) }
    "modCompileOnly"(libs.rhino)
    "modCompileOnly"(libs.ldlib)
    "modCompileOnly"(libs.registrate)
    if (optionalMods) {
        others.forEach { "modRuntimeOnly"(it) }
        // Players may have EMI and no JEI, so the tests must pass that way as well.
        if (!hasProperty("withoutJei")) {
            "modRuntimeOnly"(libs.jei.forge)
            "modRuntimeOnly"(libs.mezz.config)
        }
        "modRuntimeOnly"(libs.sophisticated.storage)
        "modRuntimeOnly"(libs.sophisticated.core)
        // What KubeJS and AE2 need themselves. The build does not follow what a mod asks for.
        "modRuntimeOnly"(libs.rhino)
        "modRuntimeOnly"(libs.architectury)
        "modRuntimeOnly"(libs.guideme)
    }
    // Writes the map from our names in mixins to those of the released game.
    annotationProcessor("org.spongepowered:mixin:0.8.5:processor")
}

mixin {
    add(sourceSets.main.get(), "siliconics.refmap.json")
    config("siliconics.mixins.json")
}

legacyForge {
    // Stacks get the data methods of newer versions, see dev.siliconics.mc.StackData.
    interfaceInjectionData.from(common.file("interfaces.json"))
    version = libs.versions.forge.get()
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
            systemProperty("forge.enabledGameTestNamespaces", modId)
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
            // Forge builds the test world from the normal preset, so a data pack makes its dimensions flat. Ours comes with the mod.
            systemProperty("siliconics.testPack", file("gametest/packs/pocket_dimension").absolutePath)
            if (hasProperty("soak")) systemProperty("siliconicsSoakMinutes", (findProperty("soak") as String).ifBlank { "2" })
            if (hasProperty("bases")) systemProperty("siliconicsBases", (findProperty("bases") as String).ifBlank { "10" })
            if (hasProperty("team")) systemProperty("siliconicsTeam", (findProperty("team") as String).ifBlank { "10" })
            if (hasProperty("windows")) systemProperty("siliconicsWindows", (findProperty("windows") as String).ifBlank { "6" })
            if (hasProperty("only")) systemProperty("siliconicsOnly", findProperty("only") as String)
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
        "forge_version" to libs.versions.forge.get().substringAfter('-'),
        "minecraft_version" to libs.versions.minecraft.get(),
    )
    inputs.properties(values)
    filesMatching(listOf("META-INF/mods.toml", "pack.mcmeta")) { expand(values) }
    from(rootProject.file("textures/gui/logo.png")) { rename { "siliconics_logo.png" } }
    from(rootProject.file("docs/store/logo.png")) { rename { "siliconics_icon.png" } }
}

tasks.jar {
    from(coreMain.output, commonMain.output)
    from(rootProject.file("LICENSE")) { rename { "LICENSE_$modId" } }
    // The game tests are only for this project.
    exclude("dev/siliconics/test/**")
    duplicatesStrategy = DuplicatesStrategy.FAIL
    manifest.attributes("MixinConfigs" to "siliconics.mixins.json")
}

// The test server opens the world it left behind, and the tests count on a new one.
tasks.matching { it.name == "runGameTestServer" }.configureEach { doFirst { delete(rootProject.file("run/gametest/world")) } }
