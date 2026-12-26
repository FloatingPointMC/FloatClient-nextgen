plugins {
    // This version of Minecraft is not obfuscated, so Loom is set up without remapping.
    id("dev.architectury.loom-no-remap") version "1.17-SNAPSHOT" apply false
    id("com.gradleup.shadow") version "9.6.1" apply false
}

allprojects {
    group = rootProject.property("maven_group").toString()
    version = rootProject.property("mod_version").toString()
}


subprojects {
    apply(plugin = "maven-publish")
    apply(plugin = "java-library")
    apply(plugin = "base")

    configure<BasePluginExtension> {
        archivesName.set("${rootProject.property("archives_name")}-${project.name}")
    }

    repositories {
        // Add repositories to retrieve artifacts from in here.
        // You should only use this when depending on other mods because
        // Loom adds the essential maven repositories to download Minecraft and libraries from automatically.
        // See https://docs.gradle.org/current/userguide/declaring_repositories.html
        // for more information about repositories.
        if (providers.environmentVariable("GITHUB_ACTIONS").orNull != "true") {
            mavenLocal()
        }

        maven {
            name = "viaversion"
            url = uri("https://repo.viaversion.com/everything")
        }
    }

    dependencies {
        add("compileOnly", "org.projectlombok:lombok:1.18.46")
        add("annotationProcessor", "org.projectlombok:lombok:1.18.46")
        add("compileOnly", "org.jetbrains:annotations:26.1.0")
        add("annotationProcessor", "org.jetbrains:annotations:26.1.0")
    }

    configure<JavaPluginExtension> {
        // Loom will automatically attach sourcesJar to a RemapSourcesJar task and to the "build" task
        // if it is present.
        // If you remove this line, sources will not be generated.
        withSourcesJar()

        sourceCompatibility = JavaVersion.VERSION_25
        targetCompatibility = JavaVersion.VERSION_25
    }

    tasks.withType<JavaCompile>().configureEach {
        options.release.set(25)
    }

    // Configure Maven publishing.
    configure<PublishingExtension> {
        publications {
            register<MavenPublication>("mavenJava") {
                artifactId = project.extensions.getByType<BasePluginExtension>().archivesName.get()
                from(components["java"])
            }
        }

        repositories {
            maven {
                name = "GitHubPackages"
                val repository = providers.environmentVariable("GITHUB_REPOSITORY")
                    .getOrElse("FloatingPointMC/FloatClient-nextgen")
                url = uri("https://maven.pkg.github.com/${repository.lowercase()}")
                credentials {
                    username = providers.environmentVariable("USERNAME").orNull
                    password = providers.environmentVariable("TOKEN").orNull
                }
            }
        }
    }
}
