import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar

plugins {
    id("com.gradleup.shadow")
    id("dev.architectury.loom-no-remap")
}

configurations {
    create("common") {
        isCanBeResolved = true
        isCanBeConsumed = false
    }
    compileClasspath { extendsFrom(configurations["common"]) }
    runtimeClasspath { extendsFrom(configurations["common"]) }

    // Files in this configuration will be bundled into your mod using the Shadow plugin.
    // Don't use the `shadow` configuration from the plugin itself as it's meant for excluding files.
    create("shadowBundle") {
        isCanBeResolved = true
        isCanBeConsumed = false
    }
}

loom {
    accessWidenerPath = project(":common").loom.accessWidenerPath
    runs.configureEach { generateRunConfig.set(true) }

    mods {
        named("main") {
            sourceSet(project(":common").sourceSets.main.get())
        }
    }
}

repositories {
    maven {
        name = "NeoForged"
        url = uri("https://maven.neoforged.net/releases")
    }
}

dependencies {
    implementation(project(":irc-client")) { exclude(group = "io.netty") }
    add("shadowBundle", project(":irc-client")) { exclude(group = "io.netty") }
    minecraft("net.minecraft:minecraft:${rootProject.property("minecraft_version")}")
    add("neoForge", "net.neoforged:neoforge:${rootProject.property("neoforge_version")}")
    compileOnly("com.viaversion:viaversion-common:5.13.1-SNAPSHOT")
    add("common", project(":common"))
    add("common", project(mapOf("path" to ":common", "configuration" to "standaloneEventRuntime")))
    add("shadowBundle", project(":common")) { isTransitive = false }
    add("shadowBundle", project(mapOf("path" to ":common", "configuration" to "standaloneEventRuntime")))
}

tasks.named<ProcessResources>("processResources") {
    inputs.property("version", project.version)

    filesMatching("META-INF/neoforge.mods.toml") {
        expand(mapOf("version" to inputs.properties["version"]))
    }
}

// Minecraft is not obfuscated on this version, so there is no remapJar task.
// The shaded jar is the mod jar that ships.
tasks.named<Jar>("jar") {
    archiveClassifier.set("dev")
}

tasks.named<ShadowJar>("shadowJar") {
    configurations = listOf(project.configurations["shadowBundle"])
    archiveClassifier.set(null)
}

loom.neoForge.convertAccessWideners(tasks.named<ShadowJar>("shadowJar"), "floatclient_nextgen.accesswidener")

tasks.named("assemble") {
    dependsOn(tasks.named("shadowJar"))
}

configurations {
    named("apiElements") {
        outgoing.artifacts.clear()
        outgoing.artifact(tasks.named<ShadowJar>("shadowJar"))
    }
    named("runtimeElements") {
        outgoing.artifacts.clear()
        outgoing.artifact(tasks.named<ShadowJar>("shadowJar"))
    }
}
