plugins {
    `java-library`
    alias(libs.plugins.moddev)
}

java.toolchain.languageVersion = JavaLanguageVersion.of(21)

neoForge {
    neoFormVersion = libs.versions.neoform.get()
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
    compileOnly(libs.jei.common.api)
    compileOnly(libs.jspecify)
}

sourceSets.main { resources.srcDir("src/generated/resources") }

// Textures live at the root, where the drawing scripts write them. design/tex holds vanilla textures and is never copied.
tasks.processResources {
    val textures = "assets/${project.property("mod_id")}/textures"
    from(rootProject.file("textures/block")) { into("$textures/block") }
    from(rootProject.file("textures/part")) { into("$textures/block/part") }
    from(rootProject.file("textures/item")) { into("$textures/item") }
    from(rootProject.file("textures/gui")) { into("$textures/gui") }
    // 1.21.1 finds armour layers by material name under models/armor.
    from(rootProject.file("textures/entity/clean_suit.png")) {
        into("$textures/models/armor")
        rename { "clean_suit_layer_1.png" }
    }
    from(rootProject.file("textures/entity/clean_suit_leggings.png")) {
        into("$textures/models/armor")
        rename { "clean_suit_layer_2.png" }
    }
}
