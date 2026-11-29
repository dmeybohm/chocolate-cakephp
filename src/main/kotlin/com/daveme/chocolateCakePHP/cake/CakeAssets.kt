package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.PluginConfig
import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.ThemeOrPluginConfig
import com.daveme.chocolateCakePHP.findPluginConfigByName
import com.daveme.chocolateCakePHP.findRelativeFile
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VirtualFile

/**
 * A kind of asset a view helper names: a stylesheet, a script or an image.
 */
enum class AssetKind(
    val methodName: String,
    val directory: String,
    val extension: String,
) {
    CSS("css", "css", ".css"),
    SCRIPT("script", "js", ".js"),
    IMAGE("image", "img", "");

    companion object {
        fun fromMethodName(name: String?): AssetKind? =
            values().firstOrNull { it.methodName.equals(name, ignoreCase = true) }
    }
}

private val imageExtensions = setOf(
    "png", "jpg", "jpeg", "gif", "svg", "webp", "ico", "bmp", "avif", "tif", "tiff",
)

private fun isExternalAssetUrl(name: String): Boolean =
    name.contains("://") || name.startsWith("//")

/**
 * The asset path with the query string removed and the kind's extension added, as CakePHP adds
 * it: only when there was no query string and the path does not already end in it.
 */
private fun assetPathWithExtension(kind: AssetKind, path: String): String {
    val queryIndex = path.indexOf('?')
    if (queryIndex >= 0) {
        return path.substring(0, queryIndex)
    }
    return if (kind.extension.isEmpty() || path.endsWith(kind.extension))
        path
    else
        path + kind.extension
}

/**
 * The name of the file an asset name ends up at, read from the name alone, or null for an
 * external URL.
 */
fun assetFileName(kind: AssetKind, name: String): String? {
    if (name.isEmpty() || isExternalAssetUrl(name)) {
        return null
    }
    return assetPathWithExtension(kind, name).substringAfterLast('/').ifEmpty { null }
}

/**
 * Every file name an asset name can end up at, under each reading of a dotted prefix as a
 * plugin name or as part of the file name.
 */
fun assetFileNameCandidates(kind: AssetKind, name: String): Set<String> {
    val result = LinkedHashSet<String>()
    assetFileName(kind, name)?.let { result.add(it) }
    val dotIndex = name.indexOf('.')
    if (dotIndex > 0) {
        assetFileName(kind, name.substring(dotIndex + 1))?.let { result.add(it) }
    }
    return result
}

/**
 * The loaded plugin a dotted prefix names, by its plugin name or, for a vendor-namespaced
 * plugin, by its namespace written with slashes.
 */
private fun findAssetPlugin(prefix: String, settings: Settings): PluginConfig? {
    settings.findPluginConfigByName(prefix)?.let { return it }
    if (!prefix.contains('/')) {
        return null
    }
    return settings.cakeThreePluginConfigs.firstOrNull { config ->
        config.namespace.trim('\\').replace('\\', '/') == prefix
    }
}

private fun configuredWebroot(settings: Settings, config: ThemeOrPluginConfig): VirtualFile? {
    val directory = settings.configuredDirectory(config.pluginPath) ?: return null
    return findRelativeFile(directory, config.assetPath)?.takeIf { it.isDirectory }
}

/**
 * The CakePHP 2 app directory at or above [directory].
 */
private fun cakeTwoAppDirectoryAbove(directory: VirtualFile?, settings: Settings): VirtualFile? =
    generateSequence(directory) { it.parent }.firstOrNull { matchesCake2AppDirectory(it, settings) }

private fun cakeTwoThemedWebroots(appDirectory: VirtualFile): List<VirtualFile> {
    val themed = findRelativeFile(appDirectory, "View/Themed") ?: return emptyList()
    return themed.children.mapNotNull { theme ->
        theme.findChild("webroot")?.takeIf { it.isDirectory }
    }
}

/**
 * The app's webroot, which an unprefixed asset name in [viewFile] resolves in, wherever the view
 * file is: a plugin's view uses the app's webroot as well.
 */
fun appWebrootOfViewFile(project: Project, settings: Settings, viewFile: VirtualFile): VirtualFile? {
    val templatesDir = templatesDirectoryOfViewFile(project, settings, viewFile) ?: return null
    if (templatesDir is CakeTwoTemplatesDir) {
        val appDirectory = cakeTwoAppDirectoryAbove(templatesDir.directory, settings)
            ?: settings.configuredDirectory(settings.cake2AppDirectory)
        return appDirectory?.findChild("webroot")?.takeIf { it.isDirectory }
    }
    settings.rootDirectory?.findChild("webroot")?.takeIf { it.isDirectory }?.let { return it }
    if (isInConfiguredPlugin(viewFile, settings)) {
        return null
    }
    val pluginRoot = pluginRootDirectoryFromTemplatesDir(templatesDir) ?: return null
    return pluginRoot.directory.findChild("webroot")?.takeIf { it.isDirectory }
}

private fun themeWebroots(settings: Settings, appWebroot: VirtualFile?): List<VirtualFile> {
    val configured = settings.themeConfigs.mapNotNull { configuredWebroot(settings, it) }
    if (!settings.cake2Enabled) {
        return configured
    }
    val appDirectory = appWebroot?.parent?.takeIf { matchesCake2AppDirectory(it, settings) }
        ?: settings.configuredDirectory(settings.cake2AppDirectory)
        ?: return configured
    return (configured + cakeTwoThemedWebroots(appDirectory)).distinct()
}

/**
 * The files an asset name in [viewFile] can stand for. An unprefixed name gives the app's file
 * and the same-named file in each theme, since which theme is active is decided at runtime.
 */
fun resolveAssetFiles(
    project: Project,
    settings: Settings,
    viewFile: VirtualFile,
    kind: AssetKind,
    name: String,
): List<VirtualFile> {
    if (name.isEmpty() || isExternalAssetUrl(name)) {
        return emptyList()
    }
    templatesDirectoryOfViewFile(project, settings, viewFile) ?: return emptyList()

    var path = name
    var plugin: PluginConfig? = null
    val dotIndex = name.indexOf('.')
    if (dotIndex > 0) {
        plugin = findAssetPlugin(name.substring(0, dotIndex), settings)
        if (plugin != null) {
            path = name.substring(dotIndex + 1)
        }
    }

    val pathWithExtension = assetPathWithExtension(kind, path)
    val relativePath = if (pathWithExtension.startsWith("/"))
        pathWithExtension
    else
        "${kind.directory}/$pathWithExtension"

    val webroots = if (plugin != null) {
        listOfNotNull(configuredWebroot(settings, plugin))
    } else {
        val appWebroot = appWebrootOfViewFile(project, settings, viewFile)
        listOfNotNull(appWebroot) + themeWebroots(settings, appWebroot)
    }
    return webroots
        .mapNotNull { findRelativeFile(it, relativePath) }
        .filter { !it.isDirectory }
        .distinct()
}

/**
 * The webroot [file] is under: the app's, a configured plugin's or a configured theme's.
 */
fun webrootOfFile(settings: Settings, file: VirtualFile): VirtualFile? {
    if (!settings.enabled || file.isDirectory) {
        return null
    }
    val knownWebroots = HashSet<VirtualFile>()
    settings.pluginAndThemeConfigs.forEach { config ->
        configuredWebroot(settings, config)?.let { knownWebroots.add(it) }
    }
    if (settings.cake3Enabled) {
        settings.rootDirectory?.findChild("webroot")?.let { knownWebroots.add(it) }
    }
    return generateSequence(file.parent) { it.parent }.firstOrNull { directory ->
        directory in knownWebroots ||
            (settings.cake2Enabled && directory.name == "webroot" && isCakeTwoWebroot(directory, settings))
    }
}

private fun isCakeTwoWebroot(webroot: VirtualFile, settings: Settings): Boolean {
    val parent = webroot.parent ?: return false
    if (matchesCake2AppDirectory(parent, settings)) {
        return true
    }
    // View/Themed/{Name}/webroot
    val themed = parent.parent ?: return false
    val view = themed.parent ?: return false
    val app = view.parent ?: return false
    return themed.name == "Themed" && view.name == "View" && matchesCake2AppDirectory(app, settings)
}

/**
 * Whether [file] under [webroot] is the kind of file a page includes as an asset: a stylesheet,
 * a script or an image.
 */
fun isRecognizedAsset(file: VirtualFile, webroot: VirtualFile): Boolean {
    val extension = file.extension?.lowercase()
    if (extension == "css" || extension == "js" || extension in imageExtensions) {
        return true
    }
    val relativePath = VfsUtil.getRelativePath(file, webroot) ?: return false
    return relativePath.startsWith("${AssetKind.IMAGE.directory}/")
}
