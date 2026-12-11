import org.jetbrains.intellij.platform.gradle.extensions.IntelliJPlatformExtension
import org.jetbrains.intellij.platform.gradle.tasks.RunIdeTask
import org.jetbrains.intellij.platform.gradle.tasks.aware.PluginAware

// Applying the launcher here keeps Gradle from generating its full Kotlin DSL in buildSrc.
pluginManager.apply("org.jetbrains.intellij.platform.base")

val toolbox = extensions.create<ToolboxExtension>("toolbox")

val generateExtensionJson by tasks.registering(GenerateExtensionJsonTask::class) {
    extensionId.set(project.group.toString())
    extensionVersion.set(project.version.toString())
    apiVersion.set(toolbox.apiVersion)
    metaName.set(toolbox.pluginName)
    metaDescription.set(toolbox.pluginDescription)
    metaVendor.set(toolbox.pluginVendor)
    metaUrl.set(toolbox.pluginUrl)
    outputFile.set(layout.buildDirectory.file("generated/extension.json"))
}

tasks.named<Jar>("jar") {
    archiveBaseName.set(project.group.toString())
    dependsOn(generateExtensionJson)
    from(generateExtensionJson.flatMap { it.outputFile })
}

tasks.named<ProcessResources>("processResources") {
    val pluginVersion = project.version.toString()
    inputs.property("pluginVersion", pluginVersion)
    filesMatching("META-INF/plugin.xml") {
        expand("version" to pluginVersion)
    }
}

val filteredDependencies = configurations.named("runtimeClasspath").map {
    filterToolboxProvidedDependencies(it.files)
}

val generatedDependenciesJson by tasks.registering(GenerateDependenciesJsonTask::class) {
    dependsOn(tasks.named("generateLicenseReport"))
    licenseReportFile.set(layout.buildDirectory.file("reports/dependency-license/dependencies.json"))
    outputFile.set(layout.buildDirectory.file("generated/dependencies.json"))
    bundledDependencies.from(filteredDependencies)
}

val installPlugin by tasks.registering(InstallToolboxPluginTask::class) {
    dependsOn(generatedDependenciesJson)
    jarFiles.from(tasks.named<Jar>("jar"))
    extensionJsonFiles.from(generateExtensionJson.flatMap { it.outputFile })
    dependenciesFile.set(generatedDependenciesJson.flatMap { it.outputFile })
    runtimeDependencies.from(filteredDependencies)
    resourcesDir.set(layout.projectDirectory.dir("src/main/resources"))
    extensionId.set(project.group.toString())
}

val packagePlugin by tasks.registering(ToolboxPluginZipTask::class) {
    dependsOn(generatedDependenciesJson)
    jarFiles.from(tasks.named<Jar>("jar"))
    extensionJsonFiles.from(generateExtensionJson.flatMap { it.outputFile })
    dependenciesFile.set(generatedDependenciesJson.flatMap { it.outputFile })
    runtimeDependencies.from(filteredDependencies)
    resourcesDir.set(layout.projectDirectory.dir("src/main/resources"))
    archiveBaseName.set("coder-toolbox")
}

val validatePluginZip by tasks.registering(ValidateToolboxPluginZipTask::class) {
    dependsOn(packagePlugin)
    pluginFile.set(packagePlugin.flatMap { it.archiveFile })
    expectedLibraries.from(tasks.named<Jar>("jar"))
    expectedLibraries.from(filteredDependencies)
    toolboxProvidedDependencyNames.set(TOOLBOX_PROVIDED_DEPENDENCIES)
}

packagePlugin.configure {
    finalizedBy(validatePluginZip)
}

val cleanAll by tasks.registering(CleanAllTask::class) {
    dependsOn(tasks.named("clean"))
    extensionId.set(project.group.toString())
}

val publishPlugin by tasks.registering(PublishToolboxPluginTask::class) {
    dependsOn(validatePluginZip)
    extensionId.set(project.group.toString())
    pluginFile.set(packagePlugin.flatMap { it.archiveFile })
}

val ideaPluginFiles = files(tasks.named<Jar>("jar"), filteredDependencies)
val pluginId = project.group.toString()

val packageIdeaPlugin by tasks.registering(Zip::class) {
    dependsOn(generatedDependenciesJson)
    archiveBaseName.set("coder-idea")
    from(ideaPluginFiles) {
        into("$pluginId/lib")
    }
}

// Coder compiles against the Toolbox API. Only the launcher needs the IDE.
listOf("compileOnly", "testCompileOnly").forEach { scope ->
    configurations.named(scope) {
        setExtendsFrom(extendsFrom.filterNot { it.name.startsWith("intellijPlatform") })
    }
}

// The 2.20.1 base plugin expects this configuration when Gradle lists its diagnostic tasks.
configurations.resolvable("intellijPlatformComposedJar") {
    extendsFrom(configurations["implementation"], configurations["runtimeOnly"])
}

val pluginDescriptor = tasks.named<ProcessResources>("processResources").map {
    it.destinationDir.resolve("META-INF/plugin.xml")
}
tasks.configureEach {
    if (this is PluginAware) pluginXml.fileProvider(pluginDescriptor)
}

val platform = extensions.getByType<IntelliJPlatformExtension>()
val ideSandbox = platform.sandboxContainer.dir(providers.provider {
    val ide = platform.productInfo
    "ide-runner/${ide.productCode}-${ide.version}"
})

val prepareIdeSandbox = tasks.register<Sync>("prepareIdeSandbox") {
    from(ideaPluginFiles)
    into(ideSandbox.map { it.dir("plugins_runIde/$pluginId/lib") })
}

tasks.register<RunIdeTask>("runIde") {
    dependsOn(prepareIdeSandbox)
    splitMode.set(false)
    sandboxDirectory.set(ideSandbox)
    sandboxLogDirectory.set(sandboxDirectory.dir("log_runIde"))
    doFirst {
        val sandbox = sandboxDirectory.get()
        listOf("config", "system", "plugins", "log").forEach { name ->
            systemProperty("idea.$name.path", sandbox.dir("${name}_runIde").asFile.absolutePath)
        }
    }
    systemProperty("idea.plugin.in.sandbox.mode", "true")
    systemProperty("jetbrainsd.new.connection.flow.enabled", "true")
    systemProperty("jetbrainsd.toolbox.plugins.enabled", "true")
    systemProperty("idea.force.disable.non.modal.welcome.screen", "true")
    args("dontReopenProjects")
}
