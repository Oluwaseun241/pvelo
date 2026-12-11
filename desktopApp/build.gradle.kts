import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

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
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "Pvelo"
            packageVersion = "1.0.0"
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
                debMaintainer = "pvelo@localhost"
                menuGroup = "Utility"
                appCategory = "Utility"
                debPackageVersion = "1.0.0"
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
