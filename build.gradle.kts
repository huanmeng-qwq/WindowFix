import gg.meza.stonecraft.mod

plugins {
    id("gg.meza.stonecraft")
}

modSettings {
    runDirectory = rootProject.layout.projectDirectory.dir("run")
}

val currentLoader: String = property("loom.platform") as String

dependencies {
}

// Forge discovers mixin configurations through the mod JAR manifest.
tasks.jar {
    manifest.attributes["MixinConfigs"] = "windowfix.mixins.json"
}

// Compile the optional JNI observer on macOS and package it for the build host architecture.
if (System.getProperty("os.name").lowercase().contains("mac")) {
    val nativeArch = when (val arch = System.getProperty("os.arch")) {
        "aarch64", "arm64" -> "arm64"
        "amd64", "x86_64" -> "x86_64"
        else -> error("Unsupported macOS architecture: $arch")
    }
    val nativeResources = layout.buildDirectory.dir("generated/macNativeResources")
    val nativeLibrary = nativeResources.map {
        it.file("windowfix/native/macos-$nativeArch/libwindowfix_menu.dylib")
    }
    val compileMacMenuDiagnostics = tasks.register<Exec>("compileMacMenuDiagnostics") {
        val source = rootProject.file("src/main/native/macos/windowfix_menu.m")
        val javaHome = System.getProperty("java.home")
        inputs.file(source)
        inputs.property("javaHome", javaHome)
        inputs.property("nativeArch", nativeArch)
        outputs.file(nativeLibrary)
        doFirst { nativeLibrary.get().asFile.parentFile.mkdirs() }
        commandLine("xcrun", "clang", "-dynamiclib", "-fobjc-arc", "-fblocks",
            "-arch", nativeArch, "-mmacosx-version-min=11.0", "-framework", "Cocoa",
            "-I$javaHome/include", "-I$javaHome/include/darwin", source.absolutePath,
            "-o", nativeLibrary.get().asFile.absolutePath)
    }
    tasks.processResources {
        dependsOn(compileMacMenuDiagnostics)
        from(nativeResources)
    }
}

tasks.processResources {
    val currentLoader = mod.loader
    if (currentLoader != "fabric") {
        exclude("fabric.mod.json")
    }

    if (currentLoader == "neoforge") {
        exclude("META-INF/mods.toml")
    } else {
        exclude("META-INF/neoforge.mod.toml")
    }
}