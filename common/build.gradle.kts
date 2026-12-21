plugins {
    `java-library`
    alias(libs.plugins.moddev)
}

java.toolchain.languageVersion = JavaLanguageVersion.of(25)

neoForge {
    neoFormVersion = libs.versions.neoform.get()
    accessTransformers.from(rootProject.file("neoforge/src/main/resources/META-INF/accesstransformer.cfg"))
}

repositories {
    maven("https://maven.blamejared.com") { content { includeGroupByRegex("(mezz\\.jei|net\\.mezzdev).*") } }
}

dependencies {
    api(project(":core"))
    compileOnly(libs.jei.common.api)
}

sourceSets.main { resources.srcDir("src/generated/resources") }

// Textures live at the root, where the drawing scripts write them. design/tex holds vanilla textures and is never copied.
tasks.processResources {
    val textures = "assets/${project.property("mod_id")}/textures"
    from(rootProject.file("textures/block")) { into("$textures/block") }
    from(rootProject.file("textures/part")) { into("$textures/block/part") }
    from(rootProject.file("textures/item")) { into("$textures/item") }
    from(rootProject.file("textures/gui")) { into("$textures/gui") }
    from(rootProject.file("textures/entity/clean_suit.png")) { into("$textures/entity/equipment/humanoid") }
    from(rootProject.file("textures/entity/clean_suit_leggings.png")) {
        into("$textures/entity/equipment/humanoid_leggings")
        rename { "clean_suit.png" }
    }
}
