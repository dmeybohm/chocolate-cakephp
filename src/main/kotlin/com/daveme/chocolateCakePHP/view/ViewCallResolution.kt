package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.cake.CellName
import com.daveme.chocolateCakePHP.cake.TemplateAnchor
import com.daveme.chocolateCakePHP.cake.TemplateContext
import com.daveme.chocolateCakePHP.cake.TemplateNameLiteral
import com.daveme.chocolateCakePHP.cake.TemplatePath
import com.daveme.chocolateCakePHP.cake.TemplatesDir
import com.daveme.chocolateCakePHP.cake.ViewConventions
import com.daveme.chocolateCakePHP.cake.ViewFile
import com.daveme.chocolateCakePHP.cake.addViewFilenameExtension
import com.daveme.chocolateCakePHP.cake.controllerPathFromControllerFile
import com.daveme.chocolateCakePHP.cake.resolveTemplateKey
import com.daveme.chocolateCakePHP.cake.templateNameLiterals
import com.daveme.chocolateCakePHP.cake.templatesDirectoryOfViewFile
import com.daveme.chocolateCakePHP.cake.unresolvedTemplateKeysOf
import com.daveme.chocolateCakePHP.cake.viewFileOf
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.findPluginConfigByName
import com.daveme.chocolateCakePHP.core.findRelativeFile
import com.daveme.chocolateCakePHP.core.virtualFilesToPsiFiles
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiFile
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.MethodReference

/**
 * A place a view name is looked for: a path under a templates directory.
 */
data class ViewCandidate(val templatesDir: TemplatesDir, val location: ViewFileLocation) {

    /**
     * The file at this place, when it exists.
     */
    fun toVirtualFile(): VirtualFile? = location.toVirtualFile(templatesDir)
}

/**
 * Where a view name is looked for, and the paths it can be created at, the default first.
 */
data class ViewCallResolution(
    val candidates: List<ViewCandidate>,
    val createLocations: List<ViewFileLocation>,
    /**
     * Where the name is looked for when no candidate has a file: the other plugins, one of which
     * may be the theme.
     */
    val fallbackCandidates: List<ViewCandidate> = emptyList(),
    /**
     * Whether the name can also be looked for under a template path that can't be read.
     */
    val isPartlyUnknown: Boolean = false,
) {
    /**
     * The files the name reaches, in the order the framework looks for them.
     */
    fun files(project: Project): List<PsiFile> {
        val files = candidates.mapNotNull { it.toVirtualFile() }
            .ifEmpty { fallbackCandidates.mapNotNull { it.toVirtualFile() } }
        return virtualFilesToPsiFiles(project, files).toList()
    }

    /**
     * This resolution followed by [other], for a name looked for in more than one kind of
     * templates directory.
     */
    operator fun plus(other: ViewCallResolution): ViewCallResolution =
        ViewCallResolution(
            (candidates + other.candidates).distinct(),
            (createLocations + other.createLocations).distinct(),
            (fallbackCandidates + other.fallbackCandidates).distinct(),
            isPartlyUnknown || other.isPartlyUnknown,
        )
}

/**
 * Where [name], passed to the view method [method] (`element` or `render`) in [callingFile], is
 * looked for, or null when the call names no file there.
 *
 * A name with no prefix naming a configured plugin is looked for in the plugins of the
 * controllers rendering the calling file, and a prefixed name in its plugin, then in the app and
 * its themes. Each plugin's override directory in the app is looked in ahead of the plugin.
 * A relative name is looked for under the template path of each of those controllers.
 * An element is looked for under the routing prefixes of the controllers rendering the calling
 * file ahead of the element directory itself. Every name is looked for last in the framework's
 * own templates. Neither is a place the name can be created at.
 */
fun viewCallResolution(
    project: Project,
    settings: Settings,
    callingFile: VirtualFile,
    method: String,
    name: String,
): ViewCallResolution? {
    val calling = viewFileOf(project, settings, callingFile) ?: return null
    val projectDir = project.guessProjectDir() ?: return null
    val conventions = calling.conventions
    val (path, prefixPlugin) = conventions.resolveName(name, settings)
    if (path.isEmpty()) {
        return null
    }
    val elementPrefix = "${conventions.elementDirectory}/"
    val isElement = method.equals("element", ignoreCase = true)
    if (!isElement && !method.equals("render", ignoreCase = true)) {
        return null
    }
    val renderers = RenderingControllers.renderers(project, calling)
    val rootedPath = when {
        isElement -> elementPrefix + path
        path.startsWith("/") -> path.substring(1)
        else -> conventions.dotRootedPath(path)
    }
    val pluginsByPath = if (rootedPath != null) {
        mapOf(resolveTemplateKey(rootedPath) to renderers.map { it.plugin }.ifEmpty { listOf(calling.plugin) })
    } else {
        // Any controller can render a layout:
        if (conventions.isLayoutKey(calling.templateKey)) {
            return null
        }
        val contexts = if (renderers.isEmpty()) {
            listOf(ownDirectoryContext(project, settings, calling, callingFile) ?: return null)
        } else {
            renderers.mapNotNull { it.context(conventions) }
        }
        val dataViewDirectory = dataViewDirectoryOf(callingFile, settings)
        contexts.groupBy({ relativePathOf(name, it, dataViewDirectory, settings) }, { it.plugin })
    }
    val isPartlyUnknown = rootedPath == null && renderers.any { it.path == TemplatePath.Unreadable }

    val roots = TemplateRoots(project, settings, conventions)
    return pluginsByPath.mapNotNull { (relativePath, contextPlugins) ->
        if (relativePath == null) {
            return@mapNotNull null
        }
        val filename = addViewFilenameExtension(conventions, relativePath, settings, convertCase = false)
        val paths = TemplateRootPaths(projectDir, filename)
        // An element is looked for under each routing prefix of the request first, the innermost first:
        val prefixedPaths = if (isElement && conventions.hasRoutingPrefixDirectories) {
            routingPrefixesOf(project, calling).map { TemplateRootPaths(projectDir, "$it/$filename") }
        } else {
            emptyList()
        }
        val plugins = (if (prefixPlugin != null) listOf(prefixPlugin) else contextPlugins.filterNotNull()).distinct()
        // A prefixed name lands in the app when its plugin lacks the file, which is all a plugin
        // with no directory can do:
        val createInApp = prefixPlugin == null || plugins.none { roots.plugin(it).isNotEmpty() }
        roots.lookUp(conventions, plugins, prefixedPaths + paths, paths, createInApp = createInApp)
    }.reduceOrNull { a, b -> a + b }?.copy(isPartlyUnknown = isPartlyUnknown)
}

/**
 * Where a file at [paths] is looked for, from the plugins [plugins] or from the app when there
 * are none, and the places it can be created at. [paths] are in the order they are looked for,
 * and [mainPaths] is the one a file is created at and looked for in the framework.
 *
 * The app's override directory for each plugin is looked in ahead of the plugin, then the app,
 * the themes, and the framework. The other plugins, except [notFallingBackTo], are looked in only
 * when none of these has the file. A theme, or another plugin, is looked in after its own
 * override directory for each plugin.
 */
internal fun TemplateRoots.lookUp(
    conventions: ViewConventions,
    plugins: List<String>,
    paths: List<TemplateRootPaths>,
    mainPaths: TemplateRootPaths,
    createInApp: Boolean,
    notFallingBackTo: List<String> = emptyList(),
): ViewCallResolution {
    // A theme's own override directory for each plugin comes before the theme:
    fun TemplateRootPaths.inThemes(roots: List<TemplateRoot>): List<ViewCandidate> =
        roots.flatMap { root ->
            plugins.flatMap { plugin -> candidates(listOf(root), conventions.overridePrefix(plugin)) } +
                candidates(listOf(root))
        }
    val candidates = paths.flatMap { candidatePaths ->
        plugins.flatMap { plugin ->
            candidatePaths.candidates(app, conventions.overridePrefix(plugin)) +
                candidatePaths.candidates(plugin(plugin))
        } + candidatePaths.candidates(app) + candidatePaths.inThemes(themes)
    } + mainPaths.candidates(framework)
    val createRoots = plugins.mapNotNull { plugin(it).firstOrNull() } +
        (if (createInApp) app.take(1) else emptyList())
    val fallback = paths.flatMap { candidatePaths ->
        candidatePaths.inThemes(otherPlugins(plugins + notFallingBackTo).flatMap { plugin(it) })
    }
    return ViewCallResolution(
        candidates.distinct(),
        createRoots.map { mainPaths.location(it) }.distinct(),
        (fallback - candidates.toSet()).distinct(),
    )
}

/**
 * A name a view call gives, and where it is looked for.
 */
data class ViewCallName(val literal: TemplateNameLiteral, val resolution: ViewCallResolution)

/**
 * The names the call [call] of the view method [method] in [callingFile] gives, each with where
 * it is looked for, leaving out a name that names no file there.
 */
fun viewCallNames(
    project: Project,
    settings: Settings,
    callingFile: VirtualFile,
    method: String,
    call: MethodReference,
): List<ViewCallName> {
    val resolutions = HashMap<String, ViewCallResolution?>()
    return templateNameLiterals(call.parameters.firstOrNull()).mapNotNull { literal ->
        val resolution = resolutions.getOrPut(literal.name) {
            viewCallResolution(project, settings, callingFile, method, literal.name)
        }
        resolution?.let { ViewCallName(literal, it) }
    }
}

/**
 * Where the template [templateKey] of the cell [cellName], called in [callingFile], is looked
 * for, or null when the calling file is not a view file or the cell's plugin prefix names no
 * plugin the project has. [templateKey] is a path under a templates directory, without the
 * extension.
 *
 * The template of a cell with no plugin prefix is looked for in the app and its themes. A
 * plugin cell's is looked for in the plugin's override directory in the app, then the plugin,
 * then the app and its themes.
 */
fun cellCallResolution(
    project: Project,
    settings: Settings,
    callingFile: VirtualFile,
    cellName: CellName,
    templateKey: String,
): ViewCallResolution? {
    val templatesDir = templatesDirectoryOfViewFile(project, settings, callingFile) ?: return null
    return cellCallResolution(project, settings, templatesDir.conventions, cellName, templateKey)
}

/**
 * Where the template [templateKey] of the cell [cellName] is looked for, in the templates
 * directories of [conventions], or null when the cell's plugin prefix names no plugin the project
 * has.
 */
fun cellCallResolution(
    project: Project,
    settings: Settings,
    conventions: ViewConventions,
    cellName: CellName,
    templateKey: String,
): ViewCallResolution? {
    val projectDir = project.guessProjectDir() ?: return null
    if (templateKey.isEmpty()) {
        return null
    }
    val roots = TemplateRoots(project, settings, conventions)
    val plugin = cellName.plugin
    if (plugin != null && !isKnownPlugin(settings, roots, conventions.overridePrefix(plugin), plugin)) {
        return null
    }
    val filename = addViewFilenameExtension(conventions, templateKey, settings, convertCase = false)
    val paths = TemplateRootPaths(projectDir, filename)
    return roots.lookUp(conventions, listOfNotNull(plugin), listOf(paths), paths, createInApp = true)
}

/**
 * The path under a templates directory of the relative name [name] given in a view file, in the data
 * view subdirectory [dataViewDirectory] if any, when it renders in [context], or null when the name
 * is of no template there.
 */
internal fun relativePathOf(
    name: String,
    context: TemplateContext,
    dataViewDirectory: String?,
    settings: Settings,
): String? {
    // The anchor decides where the name is, even when its path comes to nothing there:
    val key = unresolvedTemplateKeysOf(name, context, settings).first()
    val takesDataViewDirectory = when (val anchor = key.anchor) {
        is TemplateAnchor.UnderPath -> !"/${anchor.path}".endsWith("/$dataViewDirectory/")
        is TemplateAnchor.ByRootRule -> context.conventions != ViewConventions.CakeTwo
        TemplateAnchor.ByLeadingSlash, TemplateAnchor.ByLeadingDot -> false
    }
    return if (dataViewDirectory != null && takesDataViewDirectory) {
        key.dataViewKey(dataViewDirectory, context.conventions)
    } else {
        resolveTemplateKey(key.key)
    }
}

/**
 * The data view subdirectory the view file [file] is in, or null when it is in none.
 */
internal fun dataViewDirectoryOf(file: VirtualFile, settings: Settings): String? =
    file.parent?.name?.takeIf { it in settings.dataViewExtensions }

/**
 * The routing prefixes a request rendering [calling] can have, each with the prefixes it is
 * nested in after it: `Admin/Reports`, then `Admin`. They are the prefixes of the controllers
 * rendering it, or, when none is known to, the directories its own directory is nested in.
 */
private fun routingPrefixesOf(project: Project, calling: ViewFile): List<String> {
    val phpIndex = PhpIndex.getInstance(project)
    val renderers = RenderingControllers.of(project, calling)
    val prefixes = if (renderers.isNotEmpty()) {
        renderers.flatMap { phpIndex.getClassesByFQN(it) }
            .mapNotNull { phpClass ->
                phpClass.containingFile?.virtualFile?.let { controllerPathFromControllerFile(it) }
            }
            .map { it.prefix }
    } else if (calling.conventions.isLayoutKey(calling.templateKey) ||
        calling.conventions.isCellKey(calling.templateKey)
    ) {
        emptyList()
    } else {
        listOf(calling.directory.trimEnd('/').substringBeforeLast('/', ""))
    }
    return prefixes.filter { it.isNotEmpty() }.flatMap { prefix ->
        val parts = prefix.split('/')
        (parts.size downTo 1).map { parts.take(it).joinToString("/") }
    }.distinct()
}

// Configured, found where plugins conventionally are, or overridden in the app:
private fun isKnownPlugin(settings: Settings, roots: TemplateRoots, overridePrefix: String, plugin: String): Boolean =
    settings.findPluginConfigByName(plugin) != null ||
        roots.plugin(plugin).isNotEmpty() ||
        roots.app.any { root -> findRelativeFile(root.templatesDir()?.directory, overridePrefix.trimEnd('/')) != null }
