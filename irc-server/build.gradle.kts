import com.github.jengelman.gradle.plugins.shadow.transformers.Log4j2PluginsCacheFileTransformer

plugins {
    id("java")
    id("com.gradleup.shadow")
}

group = "io.github.floatingpointmc.client"
version = "0.0.3-SNAPSHOT"

repositories {
    mavenCentral()
    exclusiveContent {
        forRepository { mavenLocal() }
        filter {
            includeModule("io.github.floatingpointmc", "sanctionmanager-core")
            includeModule("io.github.floatingpointmc", "sanctionmanager-api")
        }
    }
}

dependencies {
    api(project(":irc-common"))
    implementation("io.github.floatingpointmc:fpt-server:0.1.1")
    implementation("io.github.floatingpointmc:fpt-transport-netty:0.1.1")
    implementation("io.netty:netty-codec-http")
    implementation("io.netty:netty-common:4.2.19.Final")
    implementation("io.netty:netty-handler:4.2.19.Final")
    implementation("org.jline:jline:4.4.3")
    implementation("org.apache.logging.log4j:log4j-api:2.26.1")
    implementation("org.apache.logging.log4j:log4j-core:2.26.1")
    annotationProcessor("org.apache.logging.log4j:log4j-core:2.26.1")
    implementation("com.zaxxer:HikariCP:7.1.0")
    runtimeOnly("org.mariadb.jdbc:mariadb-java-client:3.5.11")
    implementation("io.lettuce:lettuce-core:7.9.0.RELEASE")
    implementation("io.github.floatingpointmc:sanctionmanager-core:1.0-SNAPSHOT") {
        exclude(group = "com.mysql")
        exclude(group = "org.postgresql")
        exclude(group = "org.xerial")
    }
    implementation(platform("io.netty:netty-bom:4.2.19.Final"))
    runtimeOnly("org.apache.logging.log4j:log4j-slf4j2-impl:2.26.1")
    testImplementation(platform("org.junit:junit-bom:6.0.0"))
    testImplementation(project(":irc-client"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(
        listOf(
            "-Alog4j.graalvm.groupId=${project.group}",
            "-Alog4j.graalvm.artifactId=${project.name}"
        )
    )
}

tasks.shadowJar {
    filesMatching("META-INF/*.kotlin_module") { duplicatesStrategy = DuplicatesStrategy.INCLUDE }
    mergeServiceFiles()
    filesMatching("META-INF/services/**") { duplicatesStrategy = DuplicatesStrategy.INCLUDE }
    transform<Log4j2PluginsCacheFileTransformer>()
    filesMatching("**/Log4j2Plugins.dat") { duplicatesStrategy = DuplicatesStrategy.INCLUDE }
    archiveFileName.set("float-irc.jar")
    isZip64 = true
}

tasks.jar {
    archiveClassifier.set("plain")
    manifest {
        attributes["Main-Class"] = "io.github.floatingpointmc.client.irc.server.Main"
    }
}

tasks.test {
    useJUnitPlatform()
    workingDir(layout.buildDirectory.get().asFile)
}
