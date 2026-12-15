import com.github.jengelman.gradle.plugins.shadow.transformers.Log4j2PluginsCacheFileTransformer

plugins {
    id("java")
    id("com.gradleup.shadow")
}

group = "io.github.floatingpointmc.client"
version = "0.0.3-SNAPSHOT"

repositories {
    mavenCentral()
    mavenLocal()
}

dependencies {
    api(project(":irc-common"))
    implementation("io.github.floatingpointmc:fpt-server:0.1.1")
    implementation("io.github.floatingpointmc:fpt-transport-netty-websocket:0.1.1")
    implementation("io.netty:netty-common:4.2.19.Final")
    implementation("org.jline:jline:4.4.3")
    implementation("org.apache.logging.log4j:log4j-api:2.26.0")
    implementation("org.apache.logging.log4j:log4j-core:2.26.0")
    annotationProcessor("org.apache.logging.log4j:log4j-core:2.26.0")
    implementation("com.zaxxer:HikariCP:7.1.0")
    runtimeOnly("org.mariadb.jdbc:mariadb-java-client:3.5.6")
    testImplementation(platform("org.junit:junit-bom:6.0.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.shadowJar {
    archiveClassifier.set("")
    isZip64 = true
}

tasks.jar {
    manifest {
        attributes["Main-Class"] = "io.github.floatingpointmc.client.irc.server.Main"
    }
}

tasks.test {
    useJUnitPlatform()
}