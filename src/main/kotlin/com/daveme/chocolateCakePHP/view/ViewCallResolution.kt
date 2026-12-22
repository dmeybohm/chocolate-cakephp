package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.CakeThreePluginConfig
import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.CakeFourTemplatesDir
import com.daveme.chocolateCakePHP.cake.CakeThreeTemplatesDir
import com.daveme.chocolateCakePHP.cake.CakeTwoTemplatesDir
import com.daveme.chocolateCakePHP.cake.CellName
import com.daveme.chocolateCakePHP.cake.TemplateNameLiteral
import com.daveme.chocolateCakePHP.cake.TemplatesDir
import com.daveme.chocolateCakePHP.cake.ViewPath
import com.daveme.chocolateCakePHP.cake.addViewFilenameExtension
import com.daveme.chocolateCakePHP.cake.cakeTwoUnits
import com.daveme.chocolateCakePHP.cake.controllerPathFromControllerFile
import com.daveme.chocolateCakePHP.cake.inflectedTemplateName
import com.daveme.chocolateCakePHP.cake.templateNameLiterals
import com.daveme.chocolateCakePHP.cake.templatesDirectoryOfViewFile
import com.daveme.chocolateCakePHP.effectivePluginName
import com.daveme.chocolateCakePHP.findPluginConfigByName
import com.daveme.chocolateCakePHP.findRelativeFile
import com.daveme.chocolateCakePHP.pathRelativeToProjectRoot
import com.daveme.chocolateCakePHP.resolveViewPath
import com.daveme.chocolateCakePHP.virtualFilesToPsiFiles
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiFile
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.MethodReference

/**
 * A place a view name is looked for: a path under a templates directory.
 */
data class ViewCandidate(val templatesDir: TemplatesDir, val viewPath: ViewPath) {

    /**
     * The file at this place, when it exists.
     */
    fun toVirtualFile(): VirtualFile? = viewPath.toVirtualFile(templatesDir)
}

/**
 * Where a view name is looked for, and the paths it can be created at, the default first.
 */
data class ViewCallResolution(
    val candidates: List<ViewCandidate>,
    val createPaths: List<ViewPath>,
    /**
     * Where the name is looked for when no candidate has a file: the other plugins, one of which
     * may be the theme.
     */
    val fallbackCandidates: List<ViewCandidate> = emptyList(),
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
            (createPaths + other.createPaths).distinct(),
            (fallbackCandidates + other.fallbackCandidates).distinct(),
        )
}

/**
 * Where [name], passed to the view method [method] (`element` or `render`) in [callingFile], is
 * looked for, or null when the call names no file there.
 *
 * A name with no prefix naming a configured plugin is looked for in the plugins of the
 * controllers rendering the calling file, and a prefixed name in its plugin, then in the app and
 * its themes. Each plugin's override directory in the app is looked in ahead of the plugin.
 * A relative name with a slash can be under a different path for each of those controllers, and is
 * looked for under all of them.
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
    val templatesDir = templatesDirectoryOfViewFile(project, settings, callingFile) ?: return null
    val projectDir = project.guessProjectDir() ?: return null
    val structure = calling.structure
    val (path, prefixPlugin) = structure.resolveName(name, settings)
    if (path.isEmpty()) {
        return null
    }
    val elementPrefix = "${templatesDir.elementDirName}/"
    val isElement = method.equals("element", ignoreCase = true)
    val isRooted = path.startsWith("/") || structure.dotRootedPath(path) != null
    // A relative name resolves in the rendering controller's directory, which an element or
    // layout does not say:
    val hasNoDirectory = calling.templateKey.startsWith(elementPrefix) || structure.isLayoutKey(calling.templateKey)
    if (!isElement && (!method.equals("render", ignoreCase = true) || (hasNoDirectory && !isRooted))) {
        return null
    }
    val contexts = RenderingControllers.renderers(project, calling)
        .map { TemplateContext(structure, it.plugin, emptyList(), calling.directory, it.controllerName) }
        .ifEmpty { listOf(TemplateContext(structure, calling.plugin, emptyList(), calling.directory)) }
    val pluginsByPath = contexts.groupBy(
        { context ->
            when {
                isElement -> resolveViewPath(elementPrefix + path)
                path.startsWith("/") -> resolveViewPath(path.substring(1))
                else -> relativePathOf(name, context, calling, callingFile, settings)
            }
        },
        { context -> prefixPlugin ?: context.plugin }
    )

    val roots = TemplateRoots(project, settings, templatesDir)
    return pluginsByPath.mapNotNull { (relativePath, contextPlugins) ->
        if (relativePath == null) {
            return@mapNotNull null
        }
        val filename = addViewFilenameExtension(templatesDir, relativePath, settings, convertCase = false)
        val paths = TemplateRootPaths(projectDir, filename)
        // An element is looked for under each routing prefix of the request first, the innermost first:
        val prefixedPaths = if (isElement && structure.hasRoutingPrefixDirectories)
            routingPrefixesOf(project, calling).map { TemplateRootPaths(projectDir, "$it/$filename") }
        else
            emptyList()
        val plugins = contextPlugins.filterNotNull().distinct()
        // A prefixed name lands in the app when its plugin lacks the file, which is all a plugin
        // with no directory can do:
        val createInApp = prefixPlugin == null || plugins.none { roots.plugin(it).isNotEmpty() }
        roots.lookUp(structure, plugins, prefixedPaths + paths, paths, createInApp = createInApp)
    }.reduceOrNull { a, b -> a + b }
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
    structure: TemplateDirStructure,
    plugins: List<String>,
    paths: List<TemplateRootPaths>,
    mainPaths: TemplateRootPaths,
    createInApp: Boolean,
    notFallingBackTo: List<String> = emptyList(),
): ViewCallResolution {
    // A theme's own override directory for each plugin comes before the theme:
    fun TemplateRootPaths.inThemes(roots: List<TemplateRoot>): List<ViewCandidate> =
        roots.flatMap { root ->
            plugins.flatMap { plugin -> candidates(listOf(root), structure.overridePrefix(plugin)) } + candidates(listOf(root))
        }
    val candidates = paths.flatMap { candidatePaths ->
        plugins.flatMap { plugin ->
            candidatePaths.candidates(app, structure.overridePrefix(plugin)) +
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
        createRoots.map { mainPaths.viewPath(it) }.distinct(),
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
    return cellCallResolution(project, settings, templatesDir, cellName, templateKey)
}

/**
 * Where the template [templateKey] of the cell [cellName] is looked for, with templates
 * directories of the same kind as [templatesDir], or null when the cell's plugin prefix names no
 * plugin the project has.
 */
fun cellCallResolution(
    project: Project,
    settings: Settings,
    templatesDir: TemplatesDir,
    cellName: CellName,
    templateKey: String,
): ViewCallResolution? {
    val projectDir = project.guessProjectDir() ?: return null
    if (templateKey.isEmpty()) {
        return null
    }
    val structure = TemplateDirStructure.of(templatesDir)
    val roots = TemplateRoots(project, settings, templatesDir)
    val plugin = cellName.plugin
    if (plugin != null && !isKnownPlugin(settings, roots, structure.overridePrefix(plugin), plugin)) {
        return null
    }
    val filename = addViewFilenameExtension(templatesDir, templateKey, settings, convertCase = false)
    val paths = TemplateRootPaths(projectDir, filename)
    return roots.lookUp(structure, listOfNotNull(plugin), listOf(paths), paths, createInApp = true)
}

/**
 * The path under a templates directory of the relative name [name] given in [calling], when it
 * renders in [context], or null when the name is of no template there.
 */
internal fun relativePathOf(
    name: String,
    context: TemplateContext,
    calling: ViewFile,
    callingFile: VirtualFile,
    settings: Settings,
): String? {
    // The anchor decides where the name is, even when its path comes to nothing there:
    val key = unresolvedTemplateKeysOf(name, context, settings).last()
    return when (key.anchor) {
        is TemplateAnchor.ByLeadingDot -> resolveViewPath(key.key)
        is TemplateAnchor.ByRootRule -> {
            val dataViewDirectory = dataViewDirectoryOf(callingFile, settings)
            if (dataViewDirectory == null || calling.structure == TemplateDirStructure.CakeTwo)
                resolveViewPath(key.key)
            else
                key.dataViewKey(dataViewDirectory, calling.structure)
        }
        else -> {
            val path = calling.structure.resolveName(name, settings).first
            resolveViewPath(directoryOf(calling, callingFile, settings) + inflectedTemplateName(path))
        }
    }
}

private fun dataViewDirectoryOf(callingFile: VirtualFile, settings: Settings): String? =
    callingFile.parent?.name?.takeIf { it in settings.dataViewExtensions }

/**
 * The directory of [calling] that a relative name is looked for in: the directory of its template
 * key, in the data view subdirectory the file is in, which the key leaves out.
 */
private fun directoryOf(calling: ViewFile, callingFile: VirtualFile, settings: Settings): String {
    val dataViewDirectory = dataViewDirectoryOf(callingFile, settings) ?: return calling.directory
    return if (calling.directory.endsWith("$dataViewDirectory/")) calling.directory else "${calling.directory}$dataViewDirectory/"
}

/**
 * The routing prefixes a request rendering [calling] can have, each with the prefixes it is
 * nested in after it: `Admin/Reports`, then `Admin`. They are the prefixes of the controllers
 * rendering it, or, when none is known to, the directories its own directory is nested in.
 */
private fun routingPrefixesOf(project: Project, calling: ViewFile): List<String> {
    val phpIndex = PhpIndex.getInstance(project)
    val renderers = RenderingControllers.of(project, calling)
    val prefixes = if (renderers.isNotEmpty())
        renderers.flatMap { phpIndex.getClassesByFQN(it) }
            .mapNotNull { phpClass -> phpClass.containingFile?.virtualFile?.let { controllerPathFromControllerFile(it) } }
            .map { it.prefix }
    else if (calling.structure.isLayoutKey(calling.templateKey) || calling.structure.isCellKey(calling.templateKey))
        emptyList()
    else
        listOf(calling.directory.trimEnd('/').substringBeforeLast('/', ""))
    return prefixes.filter { it.isNotEmpty() }.flatMap { prefix ->
        val parts = prefix.split('/')
        (parts.size downTo 1).map { parts.take(it).joinToString("/") }
    }.distinct()
}

/**
 * The view paths and candidates of one file name, under templates directories.
 */
internal class TemplateRootPaths(private val projectDir: VirtualFile, private val filename: String) {

    fun viewPath(root: TemplateRoot, prefix: String = ""): ViewPath {
        val viewPath = ViewPath(
            label = prefix + filename,
            templatePath = root.path(projectDir),
            prefix = prefix,
            relativePath = filename,
        )
        return viewPath.copy(altLabel = viewPath.fullPath)
    }

    fun candidates(roots: List<TemplateRoot>, prefix: String = ""): List<ViewCandidate> =
        roots.mapNotNull { root -> root.templatesDir()?.let { ViewCandidate(it, viewPath(root, prefix)) } }
}

// Configured, found where plugins conventionally are, or overridden in the app:
private fun isKnownPlugin(settings: Settings, roots: TemplateRoots, overridePrefix: String, plugin: String): Boolean =
    settings.findPluginConfigByName(plugin) != null ||
        roots.plugin(plugin).isNotEmpty() ||
        roots.app.any { root -> findRelativeFile(root.templatesDir()?.directory, overridePrefix.trimEnd('/')) != null }

/**
 * A templates directory, named by the directory it is in and its path under that directory,
 * whether or not it exists yet.
 */
internal data class TemplateRoot(val base: VirtualFile, val subPath: String, val kind: TemplatesDir) {

    fun templatesDir(): TemplatesDir? {
        val directory = if (subPath.isEmpty()) base else findRelativeFile(base, subPath) ?: return null
        return when (kind) {
            is CakeFourTemplatesDir -> CakeFourTemplatesDir(directory)
            is CakeThreeTemplatesDir -> CakeThreeTemplatesDir(directory)
            is CakeTwoTemplatesDir -> CakeTwoTemplatesDir(directory)
        }
    }

    fun path(projectDir: VirtualFile): String {
        val basePath = pathRelativeToProjectRoot(projectDir, base)
        return listOf(basePath, subPath).filter { it.isNotEmpty() }.joinToString("/")
    }
}

/**
 * The templates directories of the app, its plugins, its themes and the framework, of the same
 * kind as a given templates directory.
 */
internal class TemplateRoots(
    private val project: Project,
    private val settings: Settings,
    private val kind: TemplatesDir,
) {
    private val root = settings.rootDirectory

    private fun root(base: VirtualFile?, subPath: String): TemplateRoot? =
        base?.let { TemplateRoot(it, subPath, kind) }

    val app: List<TemplateRoot> by lazy {
        listOfNotNull(
            when (kind) {
                is CakeFourTemplatesDir -> root(findRelativeFile(root, settings.appDirectory)?.parent, "templates")
                is CakeThreeTemplatesDir -> root(findRelativeFile(root, settings.appDirectory), "Template")
                is CakeTwoTemplatesDir -> root(findRelativeFile(root, settings.cake2AppDirectory), "View")
            }
        )
    }

    val themes: List<TemplateRoot> by lazy {
        val configured = settings.themeConfigs.mapNotNull { settings.configuredDirectory(it.pluginPath) }
        when (kind) {
            is CakeFourTemplatesDir -> configured.mapNotNull { root(it, "templates") }
            is CakeThreeTemplatesDir -> configured.mapNotNull { root(it, "src/Template") }
            is CakeTwoTemplatesDir -> {
                val themed = app.firstOrNull()?.templatesDir()?.directory?.findChild("Themed")
                    ?.children?.filter { it.isDirectory }.orEmpty()
                (configured + themed).distinct().mapNotNull { root(it, "") }
            }
        }
    }

    val framework: List<TemplateRoot> by lazy {
        // A CakePHP 2 app can also have the framework beside it, in its own `lib` directory:
        val bundled = if (kind is CakeTwoTemplatesDir) listOfNotNull(root) else emptyList()
        val frameworkDirs = listOfNotNull(findRelativeFile(root, "vendor/cakephp/cakephp")) + bundled +
            frameworkDirsOfViewClass()
        when (kind) {
            is CakeFourTemplatesDir -> frameworkDirs.mapNotNull { root(it, "templates") }
            is CakeThreeTemplatesDir -> frameworkDirs.mapNotNull { root(it, "src/Template") }
            is CakeTwoTemplatesDir -> frameworkDirs.mapNotNull { root(it, "lib/Cake/View") }
        }.distinct()
    }

    // The directory the framework's View class is installed in, wherever the vendor directory is:
    private fun frameworkDirsOfViewClass(): List<VirtualFile> {
        val (fqn, pathInFramework) = when (kind) {
            is CakeTwoTemplatesDir -> "\\View" to "lib/Cake/View/View.php"
            else -> "\\Cake\\View\\View" to "src/View/View.php"
        }
        return PhpIndex.getInstance(project).getClassesByFQN(fqn).mapNotNull { phpClass ->
            val file = phpClass.containingFile?.virtualFile ?: return@mapNotNull null
            if (!file.path.endsWith("/$pathInFramework")) {
                return@mapNotNull null
            }
            generateSequence(file) { it.parent }.drop(pathInFramework.count { it == '/' } + 1).firstOrNull()
        }
    }

    /**
     * The configured plugins other than [plugins], on the versions where a theme is a plugin.
     */
    fun otherPlugins(plugins: List<String>): List<String> =
        if (kind is CakeTwoTemplatesDir)
            emptyList()
        else
            settings.pluginConfigs.map { it.effectivePluginName() }.filter { it.isNotEmpty() && it !in plugins }.distinct()

    fun plugin(plugin: String): List<TemplateRoot> {
        val config = settings.findPluginConfigByName(plugin)
        val configured = config?.let { settings.configuredDirectory(it.pluginPath) }
        val directories = listOfNotNull(configured, findRelativeFile(root, "plugins/$plugin"))
        return when (kind) {
            is CakeFourTemplatesDir -> directories.mapNotNull { root(it, "templates") }
            is CakeThreeTemplatesDir -> {
                val srcPath = (config as? CakeThreePluginConfig)?.srcPath ?: "src"
                directories.mapNotNull { root(it, "$srcPath/Template") }
            }
            is CakeTwoTemplatesDir -> cakeTwoUnits(settings)
                .filter { it.plugin == plugin }
                .mapNotNull { root(it.directory, "View") }
        }.distinct()
    }
}
