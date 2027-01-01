// Siliconics for Voxelyn. It is a build of its own, because Voxelyn's Gradle plugin comes out of the dev kit's folder and
// brings its own Minecraft. The shared code and pictures come from the folders beside this one.
pluginManagement {
    val kit = providers.gradleProperty("voxelynKit").getOrElse("..")
    repositories {
        // Only the kit may supply Voxelyn's own plugin, whatever else is published under that name.
        exclusiveContent {
            forRepository { maven { url = uri("$kit/repo") } }
            filter { includeGroupAndSubgroups("net.voxelyn") }
        }
        gradlePluginPortal()
    }
}

rootProject.name = "siliconics"
