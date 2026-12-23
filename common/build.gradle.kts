plugins {
    id("dev.architectury.loom-no-remap")
    id("architectury-plugin")
}

architectury {
    common(rootProject.property("enabled_platforms").toString().split(","))
    compileOnly()
}

// The upstream API and provider share a Java package and must enter JPMS as one module.
val standaloneEventBundle = configurations.create("standaloneEventBundle") {
    isCanBeConsumed = false
    isCanBeResolved = true
}
configurations.compileOnly { extendsFrom(standaloneEventBundle) }

loom {
    accessWidenerPath = file("src/main/resources/floatclient_nextgen.accesswidener")
}

dependencies {
    compileOnly(project(":irc-client"))
    minecraft("net.minecraft:minecraft:${rootProject.property("minecraft_version")}")
    compileOnly("net.fabricmc:fabric-loader:${rootProject.property("fabric_loader_version")}")
    compileOnly("com.viaversion:viaversion-common:5.13.1-SNAPSHOT")
    standaloneEventBundle("io.github.vlouboos:standaloneevent-common:1.7")
    testImplementation(project(":irc-common"))
    testImplementation("io.github.vlouboos:standaloneevent-common:1.7")
    testImplementation(platform("org.junit:junit-bom:6.0.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

val standaloneEventRuntime = configurations.create("standaloneEventRuntime") {
    isCanBeConsumed = true
    isCanBeResolved = false
}

val standaloneEventJar = tasks.register<Jar>("standaloneEventJar") {
    archiveClassifier.set("standaloneevent")
    from({ standaloneEventBundle.map { zipTree(it) } })
    exclude("META-INF/MANIFEST.MF")
    duplicatesStrategy = DuplicatesStrategy.FAIL
}

artifacts {
    add(standaloneEventRuntime.name, standaloneEventJar)
}
