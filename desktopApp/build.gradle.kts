import java.util.Properties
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

compose.desktop {
    application {
        mainClass = "com.pvelo.desktop.MainKt"
        nativeDistributions {
            // Deb/Msi/Dmg require a jpackage that supports those types on the build JDK.
            // createDistributable / packageUberJar always work; packageDeb may fail on some Temurin builds.
            // Public beta ships Linux AppImage/Flatpak; other formats are experimental.
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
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
                iconFile.set(project.file("icons/pvelo.png"))
            }

            macOS {
                bundleID = "com.pvelo.desktop"
                appCategory = "public.app-category.utilities"
                iconFile.set(project.file("icons/pvelo.png"))
            }
        }
    }
}

// Local `run` keeps Demo files; packaged AppImage/Flatpak omit -Dpvelo.showDemo.
afterEvaluate {
    tasks.named<JavaExec>("run") {
        systemProperty("pvelo.showDemo", "true")
    }
}
