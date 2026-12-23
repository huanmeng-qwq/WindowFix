import me.modmuss50.mpp.MinecraftApi
import me.modmuss50.mpp.PublishModTask
import java.util.*
import java.util.zip.ZipFile

plugins {
    id("me.modmuss50.mod-publish-plugin") version "2.2.1"
}

val modProperties = Properties().apply {
    layout.projectDirectory.file("../../gradle.properties").asFile.inputStream().use { load(it) }
}
val modId = modProperties.getProperty("mod.id")
val modName = modProperties.getProperty("mod.name")
val modVersion = modProperties.getProperty("mod.version")
val changelogText = providers.environmentVariable("CHANGELOG")
val githubToken = providers.environmentVariable("GITHUB_TOKEN")
val modrinthToken = providers.environmentVariable("MODRINTH_TOKEN")
val curseForgeToken = providers.environmentVariable("CURSEFORGE_TOKEN")
val simulate = providers.gradleProperty("publishDryRun").map { it.toBooleanStrict() }.orElse(false)

// These ranges mirror the support table in the root settings.gradle.kts.
val support = Colleted().apply {
    versions("1.20.1") {
        fabric("1.21.11")
        forge("1.20.4")
    }
    versions("1.21.1"){
        forge("1.21.5")
        neoforge("1.21.8")
    }
    versions("1.21.6"){
        forge("1.21.8")
    }
    versions("1.21.9"){
        forge("1.21.11")
        neoforge("1.21.11")
    }
    versions("26.1"){
        all("26.2")
    }
    versions("26.3"){
        all("26.4.x")
    }
}.toMap()

data class Range(val loader: String, val end: String)

class RangeDsl {
    val ranges = mutableListOf<Range>()
    fun forge(end: String) {
        ranges += Range("forge", end)
    }

    fun fabric(end: String) {
        ranges += Range("fabric", end)
    }

    fun neoforge(end: String) {
        ranges += Range("neoforge", end)
    }

    fun all(end: String) {
        fabric(end)
        neoforge(end)
        forge(end)
    }
}

class Colleted {
    val versions: MutableMap<String, MutableList<Range>> = linkedMapOf()
    fun versions(version: String, ranges: (RangeDsl.() -> Unit)) {
        val rangeDsl = RangeDsl()
        rangeDsl.ranges()
        versions.getOrPut(version) { mutableListOf() }.addAll(rangeDsl.ranges)
    }

    fun toMap(): Map<String, String> {
        return linkedMapOf<String, String>().apply {
            for ((version, ranges) in versions) {
                for ((loader, end) in ranges) {
                    put("$version-$loader", end)
                }
            }
        }
    }
}

val releaseVersions by lazy {
    val versionNumber = Regex("""(\d+)\.(\d+)(?:\.(\d+))?""")
    MinecraftApi().getVersions()
        .filter { it.type == "release" }
        .mapNotNull { versionNumber.matchEntire(it.id) }
        .sortedWith(
            compareBy(
                { it.groupValues[1].toInt() },
                { it.groupValues[2].toInt() },
                { it.groupValues[3].toIntOrNull() ?: 0 },
            )
        )
        .map { it.value }
}
val supportedVersions = providers.provider {
    support.mapValues { (variant, end) ->
        val start = variant.substringBefore('-')
        val endVersion = if (end.endsWith(".x")) {
            val family = end.removeSuffix(".x")
            releaseVersions.last { it == family || it.startsWith("$family.") }
        } else {
            end
        }
        val first = releaseVersions.indexOf(start)
        val last = releaseVersions.indexOf(endVersion)
        require(first >= 0 && last >= first) { "Invalid Minecraft release range for $variant ($start to $endVersion)." }
        releaseVersions.subList(first, last + 1)
    }
}

val jars = support.keys.associateWith { variant ->
    val minecraft = variant.substringBefore('-')
    val loader = variant.substringAfter('-')
    layout.buildDirectory.file("jars/$modId-$loader-$modVersion+mc$minecraft.jar")
}

val validateRelease = tasks.register("validateRelease") {
    doLast {
        require(!changelogText.orNull.isNullOrBlank()) { "CHANGELOG is required when publishing." }
        if (!simulate.get()) {
            require(!githubToken.orNull.isNullOrBlank()) { "GITHUB_TOKEN is required when publishing." }
            require(!modrinthToken.orNull.isNullOrBlank()) { "Set the MODRINTH_TOKEN repository secret before publishing." }
            require(!curseForgeToken.orNull.isNullOrBlank()) { "Set the CURSEFORGE_TOKEN repository secret before publishing." }
        }

        val expected = jars.values.map { it.get().asFile }.toSet()
        val actual = layout.buildDirectory.dir("jars").get().asFile.listFiles()
            .orEmpty().filter { it.isFile && it.extension == "jar" }.toSet()
        val missing = expected - actual
        val unexpected = actual - expected
        require(missing.isEmpty() && unexpected.isEmpty()) {
            "Release JARs do not match configured build targets. " +
                    "Missing: ${missing.joinToString { it.name }}. Unexpected: ${unexpected.joinToString { it.name }}."
        }
        for (jar in expected) {
            ZipFile(jar).use {
                require(it.getEntry("windowfix/native/macos/libwindowfix_menu.dylib") != null) {
                    "${jar.name} is missing the Cocoa library. Publish artifacts from the macOS build."
                }
            }
        }
        supportedVersions.get().forEach { (variant, versions) ->
            logger.lifecycle("$variant supports ${versions.joinToString()}")
        }
    }
}

tasks.withType<PublishModTask>().configureEach {
    dependsOn(validateRelease)
}

publishMods {
    version.set(modVersion)
    displayName.set("$modName $modVersion")
    changelog.set(changelogText)
    dryRun.set(simulate)
    type.set(providers.environmentVariable("GITHUB_REF_NAME").orElse("master").map { branch ->
        when (branch) {
            "master" -> STABLE
            "beta" -> BETA
            else -> ALPHA
        }
    })

    github {
        accessToken.set(githubToken)
        repository.set(providers.environmentVariable("GITHUB_REPOSITORY").orElse("huanmeng-qwq/WindowFix"))
        commitish.set(providers.environmentVariable("GITHUB_SHA").orElse("master"))
        tagName.set("v$modVersion")
        file.set(jars.values.first())
        additionalFiles.from(jars.values.drop(1))
    }

    for ((variant, jar) in jars) {
        val minecraft = variant.substringBefore('-')
        val loader = variant.substringAfter('-')
        val taskSuffix = loader.replaceFirstChar { it.uppercaseChar() } + minecraft.replace(".", "_")
        val releaseName = "$modVersion"
        val gameVersions = supportedVersions.map { it.getValue(variant) }
        modrinth("modrinth$taskSuffix") {
            accessToken.set(modrinthToken)
            projectId.set("QTr3mqAi")
            displayName.set(releaseName)
            file.set(jar)
            modLoaders.add(loader)
            minecraftVersions.set(gameVersions)
            environment.set(CLIENT_ONLY)
            if (loader == "fabric") {
                requires("fabric-api")
            }
        }

        curseforge("curseforge$taskSuffix") {
            accessToken.set(curseForgeToken)
            projectId.set("1534765")
            displayName.set(releaseName)
            file.set(jar)
            modLoaders.add(loader)
            minecraftVersions.set(gameVersions)
            client.set(true)
            if (loader == "fabric") {
                requires("fabric-api")
            }
        }
    }
}
