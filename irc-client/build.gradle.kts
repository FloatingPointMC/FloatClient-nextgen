plugins {
    id("java")
}

group = "io.github.floatingpointmc.client"
version = "0.0.3-preview.1"

repositories {
    mavenCentral()
}

dependencies {
    api(project(":irc-common"))
    implementation("io.github.floatingpointmc:fpt-client:0.1.1")
    implementation("io.github.floatingpointmc:fpt-transport-netty-websocket:0.1.1")
    testImplementation(platform("org.junit:junit-bom:6.0.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("io.github.floatingpointmc:fpt-server:0.1.1")
    testImplementation("io.netty:netty-codec-http:4.2.19.Final")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}
