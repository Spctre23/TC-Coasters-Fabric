plugins {
    id("java-library")
    id("maven-publish")
    alias(libs.plugins.loom)
}

val buildNumber = System.getenv("BUILD_NUMBER") ?: "NO-CI"

group = "com.bergerkiller.bukkit"
version = "2.0.3-SNAPSHOT"

base {
    archivesName.set("TC-Coasters-Fabric")
}

repositories {
    mavenCentral()
}

// The jar of TrainCarts also has BKCommonLib and the Bukkit-compatible API in it
val trainCarts = gradle.includedBuild("TrainCarts-Fabric")
val trainCartsJar = files(trainCarts.projectDir.resolve("build/libs/TrainCarts-Fabric-2.0.6-SNAPSHOT.jar")) {
    builtBy(trainCarts.task(":jar"))
}

dependencies {
    minecraft(libs.minecraft)
    implementation(libs.fabric.loader)
    implementation(libs.fabric.api)
    implementation(trainCartsJar)

    // Are nested in the jar of TrainCarts
    listOf(libs.cloud.core, libs.cloud.annotations, libs.cloud.minecraft.extras, libs.geantyref, libs.adventure.api).forEach {
        compileOnly(it)
    }

    // Used for reading and writing coaster files. The beans functionality, which needs more libraries, is not used.
    listOf(libs.opencsv, libs.commons.text).forEach {
        implementation(it) { isTransitive = false }
        include(it) { isTransitive = false }
    }

    testImplementation(libs.junit)
    testImplementation(libs.fabric.loader.junit)
    testRuntimeOnly(libs.junit.vintage)
    testRuntimeOnly(libs.junit.platform.launcher)
}

sourceSets.main {
    // The images are stored in between the source files
    resources.srcDir("src/main/java")
    resources.exclude("**/*.java")
}

java {
    withSourcesJar()
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

loom {
    mods {
        create("tccoasters") {
            sourceSet(sourceSets.main.get())
        }
    }
}

// Tests that run on an actual (GameTest) server, in src/gametest. Run using the runGameTest task.
fabricApi {
    configureTests {
        createSourceSet = true
        modId = "tccoasters-gametest"
        enableGameTests = true
        enableClientGameTests = false
    }
}

// Runs the same tests using the jars that are released, on a regular Fabric server
val gametestJar = tasks.register<Jar>("gametestJar") {
    archiveClassifier.set("gametest")
    destinationDirectory.set(layout.buildDirectory.dir("gametest"))
    from(sourceSets.named("gametest").map { it.output })
}
val productionTestMods: Configuration = configurations.create("productionTestMods") {
    isTransitive = false
}
dependencies {
    productionTestMods(libs.fabric.api)
    productionTestMods(fabricApi.module("fabric-gametest-api-v1", libs.versions.fabric.api.get()))
}
tasks.register<net.fabricmc.loom.task.prod.ServerProductionRunTask>("productionGameTest") {
    mods.from(tasks.jar, trainCartsJar, gametestJar, productionTestMods)
    installerVersion.set(libs.versions.fabric.installer)
    runDir.set(layout.buildDirectory.dir("run/productionGameTest"))
    jvmArgs.add("-Dfabric-api.gametest")
    outputs.upToDateWhen { false }
}

// Coasters of a previous run must not be loaded again
listOf("runGameTest" to "run/gameTest", "productionGameTest" to "run/productionGameTest").forEach { (name, dir) ->
    val previous = listOf("config/TCCoasters", "world").map { layout.buildDirectory.dir("$dir/$it").get().asFile }
    tasks.matching { it.name == name }.configureEach {
        doFirst { previous.forEach { it.deleteRecursively() } }
    }
}

// The images are both in the source and the resource directories
tasks.named<Jar>("sourcesJar") {
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])
        }
    }
}

tasks {
    withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.release.set(25)
        options.compilerArgs.addAll(listOf("-Xlint:none", "-Xmaxerrs", "2000"))
    }

    test {
        useJUnitPlatform()

        // JUnit 4 must be loaded by the same class loader as the engine that runs the tests
        val junit = sourceSets.test.get().runtimeClasspath.filter { it.name.startsWith("junit-4") || it.name.startsWith("hamcrest") }
        jvmArgumentProviders.add(CommandLineArgumentProvider { listOf("-Dfabric.side=server", "-Dfabric.systemLibraries=${junit.asPath}") })
    }

    processResources {
        val properties = mapOf(
            "version" to version,
            "build" to buildNumber
        )
        inputs.properties(properties)
        filesMatching(listOf("*.yml", "fabric.mod.json")) {
            expand(properties)
        }
    }

    jar {
        from("LICENSE") { rename { "LICENSE_TC-Coasters" } }
        isPreserveFileTimestamps = false
        isReproducibleFileOrder = true
    }
}
