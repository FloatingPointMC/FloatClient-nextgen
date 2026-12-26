plugins {
    id("java")
}

group = "io.github.floatingpointmc.client"
version = "0.0.3-preview.1"

repositories {
    mavenCentral()
}

dependencies {
    api("io.github.floatingpointmc:fpt-common:0.1.1")
    testImplementation(platform("org.junit:junit-bom:6.0.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}
