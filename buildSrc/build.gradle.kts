plugins {
    `kotlin-dsl`
}

kotlin {
    jvmToolchain(21)
}

repositories {
    mavenCentral()
    gradlePluginPortal()
    maven("https://packages.jetbrains.team/maven/p/tbx/toolbox-api")
}

dependencies {
    implementation(libs.intellij.platform.gradle.plugin)
    implementation(libs.jackson.module.kotlin)
    implementation(libs.plugin.structure)
    implementation(libs.marketplace.client)
}
