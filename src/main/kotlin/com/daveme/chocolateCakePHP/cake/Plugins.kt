package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.core.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.effectivePluginName
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VirtualFile

internal val cakeTwoPluginDirectoryNames = setOf("Plugin", "plugins")

/**
 * The CakePHP 2 plugin [file] belongs to, from its path: a directory under a `Plugin` or
 * `plugins` directory (the plugin roots `CakePlugin::load()` searches, and the app's
 * `View/Plugin/{Name}` override directory), or a configured plugin's path. Null for a file
 * of the app itself.
 */
fun cakeTwoPluginName(file: VirtualFile, projectDir: VirtualFile?, settings: Settings): String? {
    var current: VirtualFile? = file.parent
    while (current != null && current != projectDir) {
        val parent = current.parent
        if (parent != null && parent.name in cakeTwoPluginDirectoryNames) {
            return current.name
        }
        current = parent
    }
    return generateSequence(file.parent) { it.parent }
        .takeWhile { it != projectDir }
        .firstNotNullOfOrNull { configuredCakeTwoPluginOfDirectory(it, settings) }
        ?.pluginName
}

/**
 * The configured CakePHP 2 plugin whose directory [directory] is.
 */
fun configuredCakeTwoPluginOfDirectory(directory: VirtualFile, settings: Settings): CakeTwoPluginConfig? =
    settings.pluginConfigs.filterIsInstance<CakeTwoPluginConfig>()
        .firstOrNull { settings.configuredDirectory(it.pluginPath) == directory }

/**
 * A directory CakePHP 2 loads classes from as one application or plugin: the app directory, or
 * a plugin directory with its name. [plugin] is null for the app.
 */
data class CakeTwoUnit(val directory: VirtualFile, val plugin: String?)

/**
 * The CakePHP 2 unit [file] belongs to: the innermost of the app directory, a child of its
 * `Plugin` directory, a child of the `plugins` directory beside it that has no `src` directory,
 * and a configured CakePHP 2 plugin's directory that contains it. Null when there is none.
 */
fun cakeTwoUnitOf(settings: Settings, file: VirtualFile): CakeTwoUnit? {
    val appDirectory = settings.configuredDirectory(settings.cakeTwoAppDirectory) ?: return null
    val configured = cakeTwoConfiguredPlugins(settings)
    var current: VirtualFile? = if (file.isDirectory) file else file.parent
    while (current != null) {
        val directory = current
        configured.firstOrNull { it.directory == directory }?.let { return it }
        if (directory == appDirectory) {
            return CakeTwoUnit(directory, null)
        }
        val parent = directory.parent
        if (parent != null) {
            if (parent.name == "Plugin" && parent.parent == appDirectory) {
                return CakeTwoUnit(directory, directory.name)
            }
            if (parent.name == "plugins" && parent.parent == appDirectory.parent &&
                directory.findChild("src")?.isDirectory != true
            ) {
                return CakeTwoUnit(directory, directory.name)
            }
        }
        current = parent
    }
    return null
}

/**
 * Every CakePHP 2 unit of the project: the app, the plugins under its `Plugin` directory and the
 * `plugins` directory beside it, and the configured CakePHP 2 plugins.
 */
fun cakeTwoUnits(settings: Settings): List<CakeTwoUnit> {
    val appDirectory = settings.configuredDirectory(settings.cakeTwoAppDirectory) ?: return emptyList()
    val result = mutableListOf(CakeTwoUnit(appDirectory, null))
    val pluginRoots = listOfNotNull(appDirectory.findChild("Plugin"), appDirectory.parent?.findChild("plugins"))
    for (root in pluginRoots.filter { it.isDirectory }) {
        for (child in root.children.filter { it.isDirectory }) {
            cakeTwoUnitOf(settings, child)?.takeIf { it.directory == child }?.let { result.add(it) }
        }
    }
    for (plugin in cakeTwoConfiguredPlugins(settings)) {
        if (result.none { it.directory == plugin.directory }) {
            result.add(plugin)
        }
    }
    return result
}

private fun cakeTwoConfiguredPlugins(settings: Settings): List<CakeTwoUnit> =
    settings.pluginConfigs.filterIsInstance<CakeTwoPluginConfig>()
        .filter { it.pluginName.isNotBlank() }
        .mapNotNull { config ->
            settings.configuredDirectory(config.pluginPath)?.let { CakeTwoUnit(it, config.pluginName) }
        }

private val cakeThreeAndLaterTemplateDirectoryNames = setOf("templates", "Template")

/**
 * The namespace of the app, whose [plugin] is null, or of a CakePHP 3+ plugin.
 */
data class UnitNamespace(val plugin: String?, val namespace: String)

/**
 * The namespaces of the app and of each configured CakePHP 3+ plugin, the app's first.
 */
fun unitNamespaces(settings: Settings): List<UnitNamespace> =
    listOf(UnitNamespace(null, settings.appNamespace)) +
        settings.cakeThreeAndLaterPluginConfigs.map { UnitNamespace(it.effectivePluginName(), it.namespace) }

/**
 * The CakePHP 3+ plugin [file] belongs to, from its path: a configured plugin's path, a directory
 * under the `plugins` directory, or the app's [overrideDirectory] for a plugin. Null for a file of
 * the app itself.
 */
fun cakeThreeAndLaterPluginName(
    file: VirtualFile,
    projectDir: VirtualFile?,
    settings: Settings,
    overrideDirectory: String
): String? {
    val configuredDirectories = settings.cakeThreeAndLaterPluginConfigs
        .filter { it.effectivePluginName().isNotBlank() }
        .mapNotNull { config -> settings.configuredDirectory(config.pluginPath)?.let { it to config } }
    var current: VirtualFile? = file.parent
    while (current != null && current != projectDir) {
        val directory = current
        configuredDirectories.firstOrNull { (configuredDirectory, _) -> configuredDirectory == directory }
            ?.let { (_, config) -> return config.effectivePluginName() }
        val parent = directory.parent
        if (parent?.name == "plugins") {
            return directory.name
        }
        if (parent?.name == overrideDirectory && parent.parent?.name in cakeThreeAndLaterTemplateDirectoryNames) {
            return directory.name
        }
        current = parent
    }
    return null
}

/**
 * Whether [file] is under the directory of a configured plugin.
 */
fun isInConfiguredPlugin(file: VirtualFile, settings: Settings): Boolean =
    settings.pluginConfigs.any { config ->
        settings.configuredDirectory(config.pluginPath)?.let { VfsUtil.isAncestor(it, file, true) } == true
    }
