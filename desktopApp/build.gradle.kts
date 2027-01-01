import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

val versionProps = Properties().apply {
    rootProject.file("version.properties").inputStream().use { load(it) }
}
val appVersionName = versionProps.getProperty("VERSION_NAME", "1.0.0")

kotlin {
    jvm()

    sourceSets {
        val jvmMain by getting {
            dependencies {
                implementation(projects.shared)
                implementation(compose.desktop.currentOs)
                implementation(libs.kotlinx.coroutines.swing)
            }
        }
    }
}

// Compose Desktop still publishes Material 2 for DesktopTheme. Pvelo uses Material 3.
configurations.configureEach {
    exclude(group = "org.jetbrains.compose.material", module = "material")
    exclude(group = "org.jetbrains.compose.material", module = "material-desktop")
}

compose.desktop {
    application {
        mainClass = "com.pvelo.desktop.MainKt"
        nativeDistributions {
            // Deb/Msi/Exe/Dmg require a jpackage that supports those types on the build JDK.
            // createDistributable / packageUberJar always work; packageDeb may fail on some Temurin builds.
            // Package on the target OS: Linux AppImage/Flatpak, Windows MSI/EXE, macOS DMG.
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Deb)
            packageName = "Pvelo"
            packageVersion = appVersionName
            description = "Offline file compression"
            copyright = "© 2026 Pvelo"
            vendor = "Pvelo"

            // SQLDelight JDBC sqlite needs java.sql; keep related modules for a usable jlink image.
            modules(
                "java.sql",
                "java.naming",
                "java.management",
                "jdk.unsupported",
                "jdk.crypto.ec",
            )

            linux {
                packageName = "pvelo"
                debMaintainer = "hello@pvelo.app"
                menuGroup = "Utility"
                appCategory = "Utility"
                debPackageVersion = appVersionName
                iconFile.set(project.file("icons/pvelo.png"))
            }

            windows {
                menuGroup = "Pvelo"
                upgradeUuid = "8c2f0d3e-6a41-4f9b-9d2a-1b7e5c4a90f2"
                shortcut = true
                menu = true
                dirChooser = true
                perUserInstall = true
                iconFile.set(project.file("icons/pvelo.ico"))
            }

            macOS {
                bundleID = "com.pvelo.desktop"
                appCategory = "public.app-category.utilities"
                dockName = "Pvelo"
                iconFile.set(project.file("icons/pvelo.icns"))
            }
        }
    }
}

fun sqliteNativeKeepPrefix(): String {
    val osName = System.getProperty("os.name").orEmpty().lowercase()
    val arch = System.getProperty("os.arch").orEmpty().lowercase()
    val osDir = when {
        osName.contains("win") -> "Windows"
        osName.contains("mac") || osName.contains("darwin") -> "Mac"
        else -> "Linux"
    }
    val archDir = when (arch) {
        "x86_64", "amd64" -> "x86_64"
        "aarch64", "arm64" -> "aarch64"
        "x86", "i386", "i686" -> "x86"
        else -> error("Unsupported CPU architecture for sqlite-jdbc natives: $arch")
    }
    return "org/sqlite/native/$osDir/$archDir/"
}

fun slimSqliteJdbcJar(jar: File, keepPrefix: String) {
    val tmp = File(jar.parentFile, "${jar.name}.slim")
    ZipFile(jar).use { zip ->
        val hasNative = zip.entries().asSequence().any { entry ->
            !entry.isDirectory && entry.name.startsWith(keepPrefix)
        }
        check(hasNative) {
            "sqlite-jdbc jar ${jar.name} has no native library under $keepPrefix"
        }
        ZipOutputStream(tmp.outputStream().buffered()).use { out ->
            zip.entries().asSequence().forEach { entry ->
                val name = entry.name
                val underNativeRoot = name.startsWith("org/sqlite/native/")
                val keep = !underNativeRoot || name.startsWith(keepPrefix) || keepPrefix.startsWith(name)
                if (!keep) return@forEach
                val copy = ZipEntry(name)
                copy.time = entry.time
                out.putNextEntry(copy)
                if (!entry.isDirectory) {
                    zip.getInputStream(entry).use { input -> input.copyTo(out) }
                }
                out.closeEntry()
            }
        }
    }
    if (jar.exists() && !jar.delete()) {
        error("Could not replace ${jar.name} with the slim sqlite-jdbc jar")
    }
    if (!tmp.renameTo(jar)) {
        tmp.copyTo(jar, overwrite = true)
        check(tmp.delete()) { "Could not remove temporary slim sqlite-jdbc jar" }
    }
}

fun slimSqliteJdbcInTree(root: File, keepPrefix: String) {
    if (!root.exists()) return
    root.walkTopDown()
        .filter { file ->
            file.isFile && file.name.startsWith("sqlite-jdbc") && file.name.endsWith(".jar")
        }
        .forEach { jar -> slimSqliteJdbcJar(jar, keepPrefix) }
}

val slimBundledSqliteNatives = tasks.register("slimBundledSqliteNatives") {
    group = "compose desktop"
    description = "Drop unused OS/CPU natives from packaged sqlite-jdbc jars"
    dependsOn(tasks.matching { it.name == "createDistributable" })
    doLast {
        val keepPrefix = sqliteNativeKeepPrefix()
        val binaries = layout.buildDirectory.dir("compose/binaries").get().asFile
        slimSqliteJdbcInTree(binaries, keepPrefix)
        logger.lifecycle("Kept sqlite-jdbc natives under $keepPrefix")
    }
}

tasks.matching {
    it.name == "createDistributable" || it.name == "createReleaseDistributable"
}.configureEach {
    finalizedBy(slimBundledSqliteNatives)
}

tasks.matching {
    it.name in setOf(
        "packageDeb",
        "packageMsi",
        "packageExe",
        "packageDmg",
        "packageDistributionForCurrentOS",
        "packageReleaseDeb",
        "packageReleaseMsi",
        "packageReleaseExe",
        "packageReleaseDmg",
        "packageReleaseDistributionForCurrentOS",
        "runDistributable",
        "runReleaseDistributable",
    )
}.configureEach {
    dependsOn(slimBundledSqliteNatives)
}
