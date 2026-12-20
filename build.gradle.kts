import groovy.json.JsonSlurper
import groovy.json.JsonOutput
import org.gradle.jvm.toolchain.JavaLanguageVersion
import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.jar.JarOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

plugins {
    java
    application
    `maven-publish`
}

val buildDate = LocalDate.now().format(DateTimeFormatter.ofPattern("yyMMdd"))
val alphaVersion = "Alpha-$buildDate"
val artifactName = "Tenacity$alphaVersion"

group = "dev.tenacity"
version = alphaVersion

repositories {
    mavenCentral()

    maven {
        name = "Clover"
        url = uri("https://maven.cloverclient.com/releases")
        content {
            includeGroup("pl.tomgirl")
        }
    }

    maven {
        name = "MinecraftLibraries"
        url = uri("https://libraries.minecraft.net/")
        content {
            includeGroup("com.mojang")
            includeGroup("com.paulscode")
            includeGroup("oshi-project")
            includeGroup("tv.twitch")
        }
    }

    maven {
        name = "ViaVersion"
        url = uri("https://repo.viaversion.com/")
        content {
            includeGroup("com.viaversion")
        }
    }

    maven {
        name = "JitPack"
        url = uri("https://jitpack.io")
        content {
            includeGroupByRegex("com\\.github\\..*")
        }
    }
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

application {
    mainClass.set("Start")
}

val generatedVersionDir = layout.buildDirectory.dir("generated/version")
val generateVersion = tasks.register("generateVersion") {
    inputs.property("version", alphaVersion)
    outputs.dir(generatedVersionDir)
    doLast {
        val file = generatedVersionDir.get().file("dev/tenacity/BuildInfo.java").asFile
        file.parentFile.mkdirs()
        file.writeText("package dev.tenacity;\n\npublic final class BuildInfo {\n    public static final String VERSION = \"$alphaVersion\";\n}\n")
    }
}

sourceSets.main {
    java.srcDir(generatedVersionDir)
}

tasks.named<JavaCompile>("compileJava") {
    dependsOn(generateVersion)
}

dependencies {
    implementation("pl.tomgirl:pylon:0.3.3")
    implementation("com.mojang:authlib:1.5.21")
    implementation("com.paulscode:codecjorbis:20101023")
    implementation("com.paulscode:codecwav:20101023")
    implementation("com.paulscode:libraryjavasound:20101123")
    implementation("com.paulscode:librarylwjglopenal:20100824") {
        exclude(group = "org.lwjgl.lwjgl")
    }
    implementation("com.paulscode:soundsystem:20120107")
    implementation("oshi-project:oshi-core:1.1")
    implementation("net.sf.jopt-simple:jopt-simple:5.0.4")
    implementation("io.netty:netty-all:4.1.67.Final")

    implementation("com.google.guava:guava:30.1.1-jre")
    implementation("com.google.guava:failureaccess:1.0.1")
    implementation("com.google.code.gson:gson:2.9.0")
    implementation("org.apache.logging.log4j:log4j-api:2.18.0")
    implementation("org.apache.logging.log4j:log4j-core:2.18.0")
    implementation("commons-codec:commons-codec:1.15")
    implementation("commons-io:commons-io:2.11.0")
    implementation("org.apache.commons:commons-lang3:3.12.0")
    implementation("org.apache.commons:commons-compress:1.21")
    implementation("commons-logging:commons-logging:1.2")
    implementation("org.apache.httpcomponents:httpclient:4.5.13")
    implementation("org.apache.httpcomponents:httpcore:4.4.14")
    implementation("org.apache.httpcomponents.client5:httpclient5:5.0.3")
    implementation("org.apache.httpcomponents.client5:httpclient5-cache:5.0.3")
    implementation("org.apache.httpcomponents.core5:httpcore5:5.0.2")
    implementation("com.fasterxml.jackson.core:jackson-databind:2.11.2")
    implementation("com.fasterxml.jackson.core:jackson-core:2.11.2")
    implementation("com.fasterxml.jackson.core:jackson-annotations:2.11.2")
    implementation("com.fasterxml.jackson.dataformat:jackson-dataformat-xml:2.13.3")
    implementation("org.yaml:snakeyaml:1.32")
    implementation("com.neovisionaries:nv-i18n:1.27")
    implementation("org.slf4j:slf4j-api:1.7.30")
    runtimeOnly("org.slf4j:slf4j-nop:2.0.1")

    implementation("org.java-websocket:Java-WebSocket:1.5.3")
    implementation("me.xdrop:fuzzywuzzy:1.4.0")
    implementation("se.michaelthelin.spotify:spotify-web-api-java:6.5.4")
    implementation("com.github.JnCrMx:discord-game-sdk4j:0.5.4")
    implementation("com.viaversion:viaversion:4.4.2")
    implementation("com.viaversion:viabackwards:4.4.2")
    implementation("com.viaversion:viarewind-core:2.0.3-SNAPSHOT")

    implementation("org.openjdk.nashorn:nashorn-core:15.7")

    compileOnly("org.projectlombok:lombok:1.18.48")
    annotationProcessor("org.projectlombok:lombok:1.18.48")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(21)
}

val mcVersion = "1.8.9"

val runDir = File(projectDir, "run")

val mcAssetsDir = File(runDir, "assets")

fun download(url: String, file: File) {
    file.parentFile.mkdirs()
    file.writeBytes(URI(url).toURL().readBytes())
}

fun sha1(file: File): String =
    MessageDigest.getInstance("SHA-1").digest(file.readBytes())
        .joinToString("") { "%02x".format(it.toInt() and 0xff) }

val downloadMcAssets = tasks.register("downloadMcAssets") {
    group = "minecraft"
    description = "下载 Minecraft $mcVersion 运行时资源到 $mcAssetsDir"
    outputs.dir(mcAssetsDir)
    doLast {
        @Suppress("UNCHECKED_CAST")
        val versions = JsonSlurper().parse(URI("https://launchermeta.mojang.com/mc/game/version_manifest.json").toURL()) as Map<String, Any?>
        @Suppress("UNCHECKED_CAST")
        val versionUrl = (versions["versions"] as List<Map<String, Any?>>).first { it["id"] == mcVersion }["url"] as String
        @Suppress("UNCHECKED_CAST")
        val index = (JsonSlurper().parse(URI(versionUrl).toURL()) as Map<String, Any?>)["assetIndex"] as Map<String, Any?>
        val indexFile = File(mcAssetsDir, "indexes/${index["id"]}.json")
        if (!indexFile.exists()) download(index["url"] as String, indexFile)

        @Suppress("UNCHECKED_CAST")
        val objects = (JsonSlurper().parse(indexFile) as Map<String, Any?>)["objects"] as Map<String, Map<String, Any?>>
        val hashes = objects.values.map { it["hash"] as String }.toSet()
        logger.lifecycle("Minecraft $mcVersion: ${hashes.size} assets")
        hashes.parallelStream().forEach { hash ->
            val file = File(mcAssetsDir, "objects/${hash.take(2)}/$hash")
            if (file.exists()) return@forEach
            download("https://resources.download.minecraft.net/${hash.take(2)}/$hash", file)
            if (sha1(file) != hash) {
                file.delete()
                error("SHA-1 mismatch: $file")
            }
        }
    }
}

tasks.jar {
    archiveFileName.set("$artifactName.jar")
    manifest {
        attributes(mapOf("Main-Class" to "Start"))
    }
}

fun JavaExec.minecraftRuntime() {
    mainClass.set("Start")
    classpath = sourceSets.main.get().runtimeClasspath
    workingDir = runDir
    dependsOn(downloadMcAssets)
    doFirst {
        runDir.mkdirs()
    }
    jvmArgs(
        "-Dtenacity.assetsDir=${mcAssetsDir.absolutePath}"
    )
}

tasks.named<JavaExec>("run") { minecraftRuntime() }

tasks.register<JavaExec>("runClient") {
    group = "minecraft"
    description = "启动 Minecraft 客户端"
    minecraftRuntime()
}

val releaseRoot = layout.buildDirectory.dir("release")
val launcherVersionId = "TenacityAlpha"

fun repositoryBase(group: String): String = when {
    group == "pl.tomgirl" -> "https://maven.cloverclient.com/releases/"
    group == "com.viaversion" -> "https://repo.viaversion.com/"
    group == "com.mojang" || group == "com.paulscode" || group == "oshi-project" || group == "net.java.dev.jna" -> "https://libraries.minecraft.net/"
    group.startsWith("com.github.") -> "https://jitpack.io/"
    else -> "https://repo1.maven.org/maven2/"
}

fun writeReleaseDocs(dir: File, body: String) {
    dir.mkdirs()
    File(dir, "使用说明.txt").writeText(body.trimIndent() + "\n", Charsets.UTF_8)
}

val fullDocsDir = layout.buildDirectory.dir("release-staging/docs-full")
val fullDocs = tasks.register("fullDocs") {
    group = "release"
    outputs.dir(fullDocsDir)
    doLast {
        val dir = fullDocsDir.get().asFile
        writeReleaseDocs(dir, """
            $artifactName 完整依赖版

            运行环境：Java 21 或更高版本

            启动方式：
            1. 保持本文件夹完整，不要只复制 jar 文件。
            2. 双击 启动.bat，或在本文件夹打开终端执行：
               java -jar $artifactName.jar

            游戏目录就是本文件夹：
            - 资源文件：assets（已附带）

            游戏运行后会在本文件夹生成 logs、saves、Tenacity 等文件。
        """)
        val bat = listOf(
            "@echo off",
            "cd /d \"%~dp0\"",
            "java -jar \"$artifactName.jar\"",
            "if errorlevel 1 pause"
        ).joinToString("\r\n", postfix = "\r\n")
        File(dir, "启动.bat").writeText(bat, Charsets.US_ASCII)
    }
}

val launcherDocsDir = layout.buildDirectory.dir("release-staging/docs-launcher")
val launcherDocs = tasks.register("launcherDocs") {
    group = "release"
    outputs.dir(launcherDocsDir)
    doLast {
        val dir = launcherDocsDir.get().asFile
        writeReleaseDocs(dir, """
            $artifactName PCL2 / HMCL 精简版

            运行环境：Java 21 或更高版本

            本压缩包不包含依赖库，启动器会根据版本 JSON 自动下载所需文件（需要联网）。

            安装：
            1. 将本压缩包解压到游戏目录（通常是 .minecraft），保持 versions 文件夹结构。
            2. 在 PCL2 或 HMCL 中刷新版本列表，选择 “$launcherVersionId” 启动。
        """)
    }
}

val fatJar = tasks.register<Jar>("fatJar") {
    group = "release"
    description = "将全部运行时依赖打包为可 java -jar 启动的 Tenacity jar"
    archiveFileName.set("$artifactName-all.jar")
    destinationDirectory.set(layout.buildDirectory.dir("libs"))
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    manifest {
        attributes(
            "Main-Class" to "Start",
            "Multi-Release" to "true"
        )
    }
    from(sourceSets.main.get().output)
    from({
        configurations.runtimeClasspath.get()
            .filter { it.isFile && it.name.endsWith(".jar") }
            .map { zipTree(it) }
    }) {
        exclude(
            "META-INF/MANIFEST.MF",
            "META-INF/INDEX.LIST",
            "META-INF/*.SF",
            "META-INF/*.DSA",
            "META-INF/*.RSA",
            "META-INF/services/**",
            "module-info.class",
            "META-INF/versions/*/module-info.class"
        )
    }
    doLast {
        val jarFile = archiveFile.get().asFile
        val services = sortedMapOf<String, LinkedHashSet<String>>()
        fun collect(sourceJar: File) {
            ZipFile(sourceJar).use { zip ->
                for (entry in zip.entries()) {
                    if (entry.isDirectory || !entry.name.startsWith("META-INF/services/")) continue
                    val providers = services.getOrPut(entry.name) { linkedSetOf() }
                    zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).useLines { lines ->
                        lines.map { it.trim() }
                            .filter { it.isNotEmpty() && !it.startsWith("#") }
                            .forEach { providers.add(it) }
                    }
                }
            }
        }
        collect(jarFile)
        configurations.runtimeClasspath.get().files
            .filter { it.isFile && it.name.endsWith(".jar") }
            .sortedBy { it.name }
            .forEach { collect(it) }
        val merged = File(jarFile.parentFile, jarFile.name + ".tmp")
        ZipFile(jarFile).use { zip ->
            JarOutputStream(merged.outputStream()).use { out ->
                for (entry in zip.entries()) {
                    if (entry.isDirectory || entry.name.startsWith("META-INF/services/")) continue
                    out.putNextEntry(ZipEntry(entry.name))
                    zip.getInputStream(entry).use { it.copyTo(out) }
                    out.closeEntry()
                }
                for ((name, providers) in services) {
                    out.putNextEntry(ZipEntry(name))
                    out.write((providers.joinToString("\n") + "\n").toByteArray(Charsets.UTF_8))
                    out.closeEntry()
                }
            }
        }
        merged.copyTo(jarFile, overwrite = true)
        merged.delete()
    }
}

val fullStageDir = layout.buildDirectory.dir("release-staging/full/$artifactName")
val stageFull = tasks.register<Sync>("stageFull") {
    group = "release"
    dependsOn(fatJar, downloadMcAssets, fullDocs)
    into(fullStageDir)
    from(fatJar.flatMap { it.archiveFile }) {
        rename { "$artifactName.jar" }
    }
    from(mcAssetsDir) {
        into("assets")
        include("indexes/**", "objects/**")
    }
    from(fullDocsDir)
}

val releaseFull = tasks.register<Zip>("releaseFull") {
    group = "release"
    description = "生成完整依赖版发布压缩包"
    dependsOn(stageFull)
    archiveFileName.set("$artifactName-Full.zip")
    destinationDirectory.set(releaseRoot)
    from(layout.buildDirectory.dir("release-staging/full"))
}

val launcherJsonFile = layout.buildDirectory.file("release-staging/launcher-json/$launcherVersionId.json")
val generateLauncherJson = tasks.register("generateLauncherJson") {
    group = "release"
    description = "生成 PCL2 / HMCL 使用的版本 JSON"
    outputs.file(launcherJsonFile)
    doLast {
        val libraries = configurations.runtimeClasspath.get().resolvedConfiguration.resolvedArtifacts
            .sortedBy { "${it.moduleVersion.id.group}:${it.moduleVersion.id.name}:${it.moduleVersion.id.version}" }
            .map { artifact ->
                val id = artifact.moduleVersion.id
                val path = "${id.group.replace('.', '/')}/${id.name}/${id.version}/${id.name}-${id.version}.jar"
                val repository = repositoryBase(id.group)
                linkedMapOf(
                    "name" to "${id.group}:${id.name}:${id.version}",
                    "url" to repository,
                    "downloads" to mapOf(
                        "artifact" to linkedMapOf(
                            "path" to path,
                            "sha1" to sha1(artifact.file),
                            "size" to artifact.file.length(),
                            "url" to repository + path
                        )
                    )
                )
            }
        val arguments = listOf(
            "--username", "\${auth_player_name}",
            "--version", "\${version_name}",
            "--gameDir", "\${game_directory}",
            "--assetsDir", "\${assets_root}",
            "--assetIndex", "\${assets_index_name}",
            "--uuid", "\${auth_uuid}",
            "--accessToken", "\${auth_access_token}",
            "--userProperties", "\${user_properties}",
            "--userType", "\${user_type}"
        ).joinToString(" ")
        val timestamp = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString()
        val manifest = linkedMapOf<String, Any>(
            "id" to launcherVersionId,
            "time" to timestamp,
            "releaseTime" to timestamp,
            "type" to "release",
            "mainClass" to "net.minecraft.client.main.Main",
            "minecraftArguments" to arguments,
            "assetIndex" to linkedMapOf(
                "id" to "1.8",
                "sha1" to "f6ad102bcaa53b1a58358f16e376d548d44933ec",
                "size" to 78494,
                "totalSize" to 114885064,
                "url" to "https://launchermeta.mojang.com/v1/packages/f6ad102bcaa53b1a58358f16e376d548d44933ec/1.8.json"
            ),
            "assets" to "1.8",
            "javaVersion" to linkedMapOf(
                "component" to "java-runtime-delta",
                "majorVersion" to 21
            ),
            "minimumLauncherVersion" to 21,
            "libraries" to libraries
        )
        val output = launcherJsonFile.get().asFile
        output.parentFile.mkdirs()
        output.writeText(JsonOutput.prettyPrint(JsonOutput.toJson(manifest)) + "\n", Charsets.UTF_8)
    }
}

val launcherStageDir = layout.buildDirectory.dir("release-staging/launcher")
val stageLauncher = tasks.register<Sync>("stageLauncher") {
    group = "release"
    dependsOn(tasks.named<Jar>("jar"), generateLauncherJson, launcherDocs)
    into(launcherStageDir)
    from(launcherJsonFile) {
        into("versions/$launcherVersionId")
        rename { "$launcherVersionId.json" }
    }
    from(tasks.named<Jar>("jar").flatMap { it.archiveFile }) {
        into("versions/$launcherVersionId")
        rename { "$launcherVersionId.jar" }
    }
    from(launcherDocsDir)
}

val releaseLauncher = tasks.register<Zip>("releaseLauncher") {
    group = "release"
    description = "生成 PCL2 / HMCL 精简版发布压缩包"
    dependsOn(stageLauncher)
    archiveFileName.set("$artifactName-PCL-HMCL.zip")
    destinationDirectory.set(releaseRoot)
    from(launcherStageDir)
}

tasks.register("releaseAll") {
    group = "release"
    description = "生成全部发布压缩包"
    dependsOn(releaseFull, releaseLauncher)
}


publishing {
    repositories {
        maven {
            name = "GitHubPackages"
            url = uri("https://github.com")
            credentials {
                username = System.getenv("USERNAME")
                password = System.getenv("TOKEN")
            }
        }
    }
    publications {
        register<MavenPublication>("gpr") {
            artifactId = "tenacity"
            from(components["java"])
        }
    }
}

