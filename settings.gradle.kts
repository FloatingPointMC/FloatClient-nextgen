pluginManagement {
    repositories {
        maven { url = uri("https://maven.fabricmc.net/") }
        maven { url = uri("https://maven.architectury.dev/") }
        maven { url = uri("https://files.minecraftforge.net/maven/") }
        gradlePluginPortal()
    }
}

rootProject.name = "floatclient-nextgen"

include("irc-common")
include("irc-client")
include("irc-server")
include("common")
include("fabric")
include("neoforge")
