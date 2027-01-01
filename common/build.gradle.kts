plugins {
    `java-library`
    alias(libs.plugins.legacyforge)
}

java.toolchain.languageVersion = JavaLanguageVersion.of(17)

legacyForge {
    // Stacks get the data methods of newer versions, see dev.siliconics.mc.StackData.
    interfaceInjectionData.from(file("interfaces.json"))
    mcpVersion = libs.versions.minecraft.get()
    parchment {
        minecraftVersion = libs.versions.parchment.minecraft.get()
        mappingsVersion = libs.versions.parchment.asProvider().get()
    }
}

repositories {
    mavenCentral { content { includeGroup("org.jspecify") } }
    maven("https://maven.blamejared.com") { content { includeGroupByRegex("(mezz\\.jei|net\\.mezzdev).*") } }
}

dependencies {
    api(project(":core"))
    "modCompileOnly"(libs.jei.common.api)
    compileOnly(libs.jspecify)
}

sourceSets.main { resources.srcDir("src/generated/resources") }

// Textures live at the root.
tasks.processResources {
    val textures = "assets/${project.property("mod_id")}/textures"
    from(rootProject.file("textures/block")) { into("$textures/block") }
    from(rootProject.file("textures/part")) { into("$textures/block/part") }
    from(rootProject.file("textures/item")) { into("$textures/item") }
    from(rootProject.file("textures/gui")) { into("$textures/gui") }
    // 1.20.1 finds armour layers by material name under models/armor.
    from(rootProject.file("textures/entity/clean_suit.png")) {
        into("$textures/models/armor")
        rename { "clean_suit_layer_1.png" }
    }
    from(rootProject.file("textures/entity/clean_suit_leggings.png")) {
        into("$textures/models/armor")
        rename { "clean_suit_layer_2.png" }
    }
}
