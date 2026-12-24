import org.gradle.api.file.DuplicatesStrategy
import org.gradle.api.tasks.Exec
import java.io.File

plugins {
    id("dev.architectury.loom-no-remap")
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

val isWindows = System.getProperty("os.name").lowercase().contains("win")
val smtcSourceDir = rootProject.layout.projectDirectory.dir("native/smtc")
val smtcBuildDir = layout.buildDirectory.dir("native/smtc")
val smtcOutputDir = layout.buildDirectory.dir("generated/natives")
val smtcOutputDll = smtcOutputDir.map { it.file("META-INF/float_smtc.dll") }

val buildSmtcDll = tasks.register("buildSmtcDll") {
    group = "build"
    description = "Compiles native/smtc into META-INF/float_smtc.dll using MSVC BuildTools."
    onlyIf { isWindows }

    inputs.file(smtcSourceDir.file("CMakeLists.txt"))
    inputs.dir(smtcSourceDir.dir("include"))
    inputs.dir(smtcSourceDir.dir("src"))
    outputs.file(smtcOutputDll)

    doLast {
        val candidates = buildList {
            System.getenv("VS_BUILDTOOLS")?.takeIf { it.isNotBlank() }?.let { add(File(it)) }
            add(File("D:\\Program Files (x86)\\Microsoft Visual Studio\\18\\BuildTools"))
            add(File("C:\\Program Files (x86)\\Microsoft Visual Studio\\2022\\BuildTools"))
            add(File("C:\\Program Files\\Microsoft Visual Studio\\2022\\Community"))
            add(File("C:\\Program Files\\Microsoft Visual Studio\\2022\\Professional"))
            add(File("C:\\Program Files\\Microsoft Visual Studio\\2022\\Enterprise"))
        }.toMutableList()

        val vswhere = File(
            System.getenv("ProgramFiles(x86)") ?: "C:\\Program Files (x86)",
            "Microsoft Visual Studio\\Installer\\vswhere.exe"
        )
        if (vswhere.isFile) {
            val proc = ProcessBuilder(
                vswhere.absolutePath,
                "-latest",
                "-products", "*",
                "-requires", "Microsoft.VisualStudio.Component.VC.Tools.x86.x64",
                "-property", "installationPath"
            ).redirectErrorStream(true).start()
            val found = proc.inputStream.bufferedReader().readText().trim()
            if (proc.waitFor() == 0 && found.isNotEmpty()) {
                candidates.add(0, File(found))
            }
        }

        val vsRoot = candidates.firstOrNull {
            File(it, "VC\\Auxiliary\\Build\\vcvars64.bat").isFile
        } ?: throw GradleException(
            "MSVC BuildTools not found. Set VS_BUILDTOOLS env var or install BuildTools with C++ x64 tools."
        )

        val vcvars = File(vsRoot, "VC\\Auxiliary\\Build\\vcvars64.bat")
        val cmake = sequenceOf(
            File(vsRoot, "Common7\\IDE\\CommonExtensions\\Microsoft\\CMake\\CMake\\bin\\cmake.exe"),
            File("C:\\Program Files\\CMake\\bin\\cmake.exe")
        ).firstOrNull { it.isFile }?.absolutePath ?: "cmake"

        val srcPath = smtcSourceDir.asFile.absolutePath
        val buildPath = smtcBuildDir.get().asFile.absolutePath
        val cmdLine =
            "call \"${vcvars.absolutePath}\" >nul && " +
                "\"$cmake\" -S \"$srcPath\" -B \"$buildPath\" -G \"NMake Makefiles\" -DCMAKE_BUILD_TYPE=Release && " +
                "\"$cmake\" --build \"$buildPath\" --target float_smtc"

        val exitCode = ProcessBuilder("cmd.exe", "/c", cmdLine)
            .inheritIO()
            .start()
            .waitFor()
        if (exitCode != 0) {
            throw GradleException("CMake/MSVC build for float_smtc.dll failed with exit code $exitCode")
        }

        val builtDll = File(buildPath, "float_smtc.dll")
        if (!builtDll.isFile) {
            throw GradleException("Expected DLL not produced at ${builtDll.absolutePath}")
        }
        val destDll = smtcOutputDll.get().asFile
        destDll.parentFile.mkdirs()
        builtDll.copyTo(destDll, overwrite = true)
    }
}

// Minecraft resolves native TTF providers under font/, while the custom atlas uses fonts/.
tasks.named<ProcessResources>("processResources") {
    dependsOn(buildSmtcDll)
    from("src/main/resources/assets/floatclient_nextgen/fonts/geist-bold.ttf") {
        into("assets/floatclient_nextgen/font")
    }
    from(smtcOutputDir) {
        include("META-INF/float_smtc.dll")
    }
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
