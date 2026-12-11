import com.github.jk1.license.render.JsonReportRenderer

plugins {
    alias(libs.plugins.kotlin)
    alias(libs.plugins.serialization)
    `java-library`
    alias(libs.plugins.dependency.license.report)
    alias(libs.plugins.ksp)
    alias(libs.plugins.gradle.wrapper)
    alias(libs.plugins.changelog)
    alias(libs.plugins.gettext)
    alias(libs.plugins.detekt)
    id("toolbox-convention")
}

repositories {
    mavenCentral()
    maven("https://packages.jetbrains.team/maven/p/tbx/toolbox-api")
    intellijPlatform { defaultRepositories() }
}

kotlin {
    jvmToolchain(21)
}

jvmWrapper {
    unixJvmInstallDir = "jvm"
    winJvmInstallDir = "jvm"
    linuxAarch64JvmUrl =
        "https://cache-redirector.jetbrains.com/intellij-jbr/jbr_jcef-21.0.5-linux-aarch64-b631.28.tar.gz"
    linuxX64JvmUrl = "https://cache-redirector.jetbrains.com/intellij-jbr/jbr_jcef-21.0.5-linux-x64-b631.28.tar.gz"
    macAarch64JvmUrl = "https://cache-redirector.jetbrains.com/intellij-jbr/jbr_jcef-21.0.5-osx-aarch64-b631.28.tar.gz"
    macX64JvmUrl = "https://cache-redirector.jetbrains.com/intellij-jbr/jbr_jcef-21.0.5-osx-x64-b631.28.tar.gz"
    windowsX64JvmUrl = "https://cache-redirector.jetbrains.com/intellij-jbr/jbr_jcef-21.0.5-windows-x64-b631.28.tar.gz"
}

dependencies {
    intellijPlatform {
        val ideType = providers.gradleProperty("ideType").orNull
        val ideBuild = providers.gradleProperty("ideBuild")
        if (ideType == null) {
            clion(ideBuild.orElse("2026.3.1"))
        } else {
            // Rider uses a Maven archive. The other IDEs use the plugin's installer selector.
            val latestBuild = if (ideType == "RD") "latest.release" else "latest"
            create(ideType, ideBuild.orElse(latestBuild))
        }
    }

    compileOnly(libs.bundles.toolbox.plugin.api)
    compileOnly(libs.bundles.serialization)
    compileOnly(libs.coroutines.core)
    implementation(libs.okhttp)
    implementation(libs.zip4j)
    implementation(libs.moshi)
    ksp(libs.moshi.codegen)
    implementation(libs.retrofit)
    implementation(libs.retrofit.moshi)
    implementation(libs.bundles.bouncycastle)

    testImplementation(kotlin("test"))
    testImplementation(libs.junit.jupiter.params)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.mokk)
    testImplementation(libs.bundles.toolbox.plugin.api)
}

toolbox {
    pluginName.set("Coder")
    pluginDescription.set("Connects your JetBrains IDE to Coder workspaces")
    pluginVendor.set("coder")
    pluginUrl.set("https://github.com/coder/coder-jetbrains-toolbox")
    apiVersion.set(libs.versions.toolbox.plugin.api)
}

changelog {
    version.set(project.version.toString())
    repositoryUrl.set("https://github.com/coder/coder-jetbrains-toolbox-plugin")
    groups.set(emptyList())
    title.set("Coder Toolbox Plugin Changelog")
}

licenseReport {
    renderers = arrayOf(JsonReportRenderer("dependencies.json"))
}

tasks.test {
    useJUnitPlatform()
}

// Detekt configuration for JetBrains compliance and code quality
detekt {
    config.setFrom("$projectDir/detekt.yml")
    buildUponDefaultConfig = true
    allRules = false
}

// Configure detekt for JetBrains compliance and code quality
tasks.withType<io.gitlab.arturbosch.detekt.Detekt>().configureEach {
    jvmTarget = "21"
    reports {
        html.required.set(true)
        xml.required.set(true)
    }
    // Fail build on detekt issues for JetBrains compliance
    ignoreFailures = false
}

gettext {
    potFile = project.layout.projectDirectory.file("src/main/resources/localization/defaultMessages.pot")
    keywords = listOf("ptrc:1c,2", "ptrl")
}
