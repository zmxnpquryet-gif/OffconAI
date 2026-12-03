import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.ZipFile

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
    }

    sourceSets {
        val desktopMain by getting {
            dependencies {
                implementation(project(":shared-core"))
                implementation(project(":shared-ui"))
                implementation(compose.desktop.currentOs)
                implementation(libs.json)
                implementation(libs.kotlinx.coroutines.swing)
                implementation(libs.androidx.sqlite.bundled)
            }
        }
        val desktopTest by getting {
            dependencies {
                implementation(libs.junit)
                implementation(libs.json)
                implementation(libs.kotlinx.coroutines.test)
                implementation(compose.desktop.currentOs)
            }
        }
    }
}

// Stages the pinned official llama.cpp Vulkan + dynamic CPU dispatch `llama-server` binary
// and its runtime shared libraries directly into the Compose Desktop app resources bundle,
// so users get a working local inference engine out of the box with zero manual setup.
val bundledEnginesRoot = layout.buildDirectory.dir("bundled-engines")
val stageBundledLlamaServer = tasks.register("stageBundledLlamaServer") {
    group = "build setup"
    description = "Downloads and stages the pinned llama-server (Vulkan + universal CPU) inside the app bundle."
    val isWindows = System.getProperty("os.name").lowercase().contains("win")
    val buildTag = "b12870"
    val assetName = if (isWindows) "llama-$buildTag-bin-win-vulkan-x64.zip" else "llama-$buildTag-bin-ubuntu-vulkan-x64.tar.gz"
    val downloadUrl = "https://github.com/ggml-org/llama.cpp/releases/download/$buildTag/$assetName"
    val expectedLinuxSha256 = "a572bb330e1a3cd617648a5d76f9691af2a222a93f9deee7415a8a5d5cbb4cb9"
    val cacheArchive = layout.buildDirectory.file("engine-cache/$assetName").get().asFile
    val outDir = bundledEnginesRoot.get().asFile.resolve("common/engines/llama-cpp")
    val marker = File(outDir, ".staged-$buildTag")
    outputs.dir(outDir)

    doLast {
        val serverBin = File(outDir, if (isWindows) "llama-server.exe" else "llama-server")
        if (marker.isFile && serverBin.isFile) return@doLast

        cacheArchive.parentFile.mkdirs()
        if (!cacheArchive.isFile || cacheArchive.length() < 10_000_000L) {
            val part = File(cacheArchive.parentFile, "$assetName.part")
            URI(downloadUrl).toURL().openStream().use { input ->
                part.outputStream().use { output -> input.copyTo(output) }
            }
            if (!isWindows) {
                val digest = MessageDigest.getInstance("SHA-256")
                    .digest(part.readBytes())
                    .joinToString("") { "%02x".format(it.toInt() and 0xFF) }
                check(digest == expectedLinuxSha256) {
                    "Bundled llama-server archive SHA-256 mismatch: expected $expectedLinuxSha256, got $digest"
                }
            }
            if (cacheArchive.exists()) cacheArchive.delete()
            check(part.renameTo(cacheArchive)) { "Failed to store $assetName" }
        }

        val extractTmp = File(cacheArchive.parentFile, "extract-$buildTag")
        extractTmp.deleteRecursively()
        extractTmp.mkdirs()
        if (isWindows) {
            ZipFile(cacheArchive).use { zip ->
                zip.entries().asSequence().forEach { entry ->
                    if (!entry.isDirectory) {
                        val dest = File(extractTmp, File(entry.name).name)
                        zip.getInputStream(entry).use { inp -> dest.outputStream().use { out -> inp.copyTo(out) } }
                    }
                }
            }
        } else {
            val proc = ProcessBuilder("tar", "-xzf", cacheArchive.absolutePath, "-C", extractTmp.absolutePath, "--strip-components=1")
                .inheritIO()
                .start()
            check(proc.waitFor() == 0) { "tar extraction failed for $assetName" }
        }

        outDir.deleteRecursively()
        outDir.mkdirs()
        val keepPredicate: (String) -> Boolean = if (isWindows) {
            { name -> name.equals("llama-server.exe", true) || name.endsWith(".dll", true) }
        } else {
            { name ->
                name == "llama-server" ||
                    name.startsWith("libllama") ||
                    name.startsWith("libggml") ||
                    name.startsWith("libmtmd")
            }
        }

        extractTmp.listFiles().orEmpty()
            .filter { keepPredicate(it.name) }
            .forEach { src ->
                val dst = File(outDir, src.name)
                // Preserve symlinks on Linux so versioned .so SONAMEs resolve cleanly.
                val srcPath = src.toPath()
                val dstPath = dst.toPath()
                if (Files.isSymbolicLink(srcPath)) {
                    Files.createSymbolicLink(dstPath, Files.readSymbolicLink(srcPath))
                } else if (src.isFile) {
                    src.copyTo(dst, overwrite = true)
                    if (src.name == "llama-server" || src.name.contains(".so")) dst.setExecutable(true)
                }
            }
        extractTmp.deleteRecursively()
        check(serverBin.isFile) { "Expected bundled llama-server at ${serverBin.absolutePath}" }
        marker.writeText(buildTag)
    }
}

val stageBundledMistralRs = tasks.register("stageBundledMistralRs") {
    group = "build setup"
    description = "Downloads and stages the pinned mistral.rs standalone binary inside the app bundle."
    val isWindows = System.getProperty("os.name").lowercase().contains("win")
    val tag = "v0.9.5"
    val assetName = if (isWindows) "mistralrs-cpu-x86_64-pc-windows-msvc.zip" else "mistralrs-cpu-x86_64-unknown-linux-gnu.tar.gz"
    val downloadUrl = "https://github.com/EricLBuehler/mistral.rs/releases/download/$tag/$assetName"
    val expectedLinuxSha256 = "9b542da90b6541abd599ff275e3246fa6e144885bdcd67d1f0aefdba1729f7b5"
    val cacheArchive = layout.buildDirectory.file("engine-cache/$assetName").get().asFile
    val outDir = bundledEnginesRoot.get().asFile.resolve("common/engines/mistral-rs")
    val marker = File(outDir, ".staged-$tag")
    outputs.dir(outDir)

    doLast {
        val bin = File(outDir, if (isWindows) "mistralrs.exe" else "mistralrs")
        if (marker.isFile && bin.isFile) return@doLast

        cacheArchive.parentFile.mkdirs()
        if (!cacheArchive.isFile || cacheArchive.length() < 10_000_000L) {
            val part = File(cacheArchive.parentFile, "$assetName.part")
            URI(downloadUrl).toURL().openStream().use { input ->
                part.outputStream().use { output -> input.copyTo(output) }
            }
            if (!isWindows) {
                val digest = MessageDigest.getInstance("SHA-256")
                    .digest(part.readBytes())
                    .joinToString("") { "%02x".format(it.toInt() and 0xFF) }
                check(digest == expectedLinuxSha256) {
                    "Bundled mistralrs archive SHA-256 mismatch: expected $expectedLinuxSha256, got $digest"
                }
            }
            if (cacheArchive.exists()) cacheArchive.delete()
            check(part.renameTo(cacheArchive)) { "Failed to store $assetName" }
        }

        outDir.deleteRecursively()
        outDir.mkdirs()
        if (isWindows) {
            ZipFile(cacheArchive).use { zip ->
                zip.entries().asSequence().forEach { entry ->
                    if (!entry.isDirectory) {
                        val dest = File(outDir, File(entry.name).name)
                        zip.getInputStream(entry).use { inp -> dest.outputStream().use { out -> inp.copyTo(out) } }
                    }
                }
            }
        } else {
            val proc = ProcessBuilder("tar", "-xzf", cacheArchive.absolutePath, "-C", outDir.absolutePath)
                .inheritIO()
                .start()
            check(proc.waitFor() == 0) { "tar extraction failed for $assetName" }
            bin.setExecutable(true)
        }
        check(bin.isFile) { "Expected bundled mistralrs at ${bin.absolutePath}" }
        marker.writeText(tag)
    }
}

tasks.matching { it.name == "prepareAppResources" || it.name == "desktopRun" }.configureEach {
    dependsOn(stageBundledLlamaServer, stageBundledMistralRs)
}

// jpackage clears the executable bit on copied app resources; restore +x on bundled engines.
tasks.matching { it.name == "createDistributable" }.configureEach {
    val binRoot = layout.buildDirectory.dir("compose/binaries/main/app")
    doLast {
        binRoot.get().asFile.walkTopDown()
            .filter { it.isFile && (it.name == "llama-server" || it.name == "mistralrs" || it.name.contains(".so")) }
            .forEach { it.setExecutable(true, false) }
    }
}

val stageDesktopIcon = tasks.register<Copy>("stageDesktopIcon") {
    from("assets/offcon.png")
    into(bundledEnginesRoot.map { it.dir("common") })
}

tasks.matching { it.name == "prepareAppResources" || it.name == "desktopRun" }.configureEach {
    dependsOn(stageDesktopIcon)
}

compose.desktop {
    application {
        mainClass = "com.localllm.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.Exe, TargetFormat.Msi)
            packageName = "OffconAI Desktop"
            packageVersion = "2.4.0"
            appResourcesRootDir.set(bundledEnginesRoot)
            linux {
                iconFile.set(project.file("assets/offcon.png"))
            }
            windows {
                iconFile.set(project.file("assets/offcon.ico"))
            }
        }
    }
}
