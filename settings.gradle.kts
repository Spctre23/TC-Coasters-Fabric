pluginManagement {
    repositories {
        maven("https://maven.fabricmc.net/") { name = "Fabric" }
        mavenCentral()
        gradlePluginPortal()
    }
}

rootProject.name = "TC-Coasters"

// The Fabric version of TrainCarts, by default in the folder next to this one. Is built together with this project.
val trainCartsDir = providers.gradleProperty("traincarts.dir").getOrElse("../TrainCarts-Fabric")
require(file(trainCartsDir).resolve("build.gradle.kts").isFile) {
    "TrainCarts-Fabric was not found in ${file(trainCartsDir)}. Specify where it is with -Ptraincarts.dir=<path>"
}
includeBuild(trainCartsDir) {
    name = "TrainCarts-Fabric"
}
