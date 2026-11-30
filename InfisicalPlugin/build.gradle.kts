import org.jetbrains.intellij.platform.gradle.TestFrameworkType
import org.jetbrains.intellij.platform.gradle.IntelliJPlatformType


        plugins {
    id("java")
    id("org.jetbrains.changelog")
    id("org.jetbrains.intellij.platform")
}

// Read more: https://plugins.jetbrains.com/docs/intellij/tools-intellij-platform-gradle-plugin.html
dependencies {
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.junit4)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testRuntimeOnly(libs.junit.vintage.engine)

    // IntelliJ Platform Gradle Plugin Dependencies Extension - read more: https://plugins.jetbrains.com/docs/intellij/tools-intellij-platform-gradle-plugin-dependencies-extension.html
    intellijPlatform {
        intellijIdea("2025.3.6.1")
        testFramework(TestFrameworkType.Platform)

        // Add plugin dependencies for compilation here:
        bundledPlugin("com.intellij.modules.json")
        bundledPlugin("com.intellij.java")
        bundledPlugin("JUnit")
        bundledPlugin("com.intellij.gradle")
        bundledPlugin("org.jetbrains.plugins.terminal")
        bundledPlugin("JavaScript")
        bundledPlugin("com.intellij.spring.boot")
        bundledPlugin("org.jetbrains.idea.maven")
        compatiblePlugin("PythonCore")
        compatiblePlugin("Pythonid")
        compatiblePlugin("dev.nx.console")
    }
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        showStandardStreams = true
    }
}

// Disabled because the legacy Ant instrumentation (Javac2) on Windows JDKs (e.g. .jdks/ms-25.0.3)
// expects a non-existent "Packages" sub-folder and aborts with a build error.
intellijPlatform {
    instrumentCode = false

    // Supported range: 2025.3 (253) to 2026.3 (263). Each major version in this range is listed
    // in pluginVerification below; raise untilBuild only together with a new verified IDE.
    pluginConfiguration {
        ideaVersion {
            untilBuild = "263.*"
        }
    }

    pluginVerification {
        ides {
            // Explicit released versions instead of the range derived from since/until-build, which
            // would also pull in EAP builds whose plugin layout is still changing.
            create(IntelliJPlatformType.IntellijIdeaUltimate, "2025.3.6.1")
            create(IntelliJPlatformType.IntellijIdeaUltimate, "2026.1.5.2")
            create(IntelliJPlatformType.IntellijIdeaUltimate, "2026.2.5.1")
            create(IntelliJPlatformType.IntellijIdeaUltimate, "2026.3.0.1")
        }
    }
}

// Sandbox IDE that opens a local test project on startup:
//   ./gradlew runIdeWithProject -PsandboxProject=C:/path/to/test-project
// (or put sandboxProject=... into ~/.gradle/gradle.properties to keep it machine-local).
intellijPlatformTesting {
    runIde {
        register("runIdeWithProject") {
            task {
                providers.gradleProperty("sandboxProject").orNull?.let { args = listOf(it) }
            }
        }
    }
}
