package com.daveme.chocolateCakePHP.view.template

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.AppDirectory
import com.daveme.chocolateCakePHP.cake.SrcDirectory
import com.daveme.chocolateCakePHP.cake.TemplateContext
import com.daveme.chocolateCakePHP.cake.ViewConventions
import com.daveme.chocolateCakePHP.cake.CellPath
import com.daveme.chocolateCakePHP.cake.ControllerPath
import com.daveme.chocolateCakePHP.cake.TemplatesDir
import com.daveme.chocolateCakePHP.cake.ActionOwnerPath
import com.daveme.chocolateCakePHP.cake.addViewFilenameExtension
import com.daveme.chocolateCakePHP.cake.inflectedTemplateName
import com.daveme.chocolateCakePHP.cake.joinTemplateKey
import com.daveme.chocolateCakePHP.cake.mainTemplatesDirs
import com.daveme.chocolateCakePHP.cake.resolveTemplateKey
import com.daveme.chocolateCakePHP.cake.topSourceDirectoryFromSourceFile
import com.daveme.chocolateCakePHP.cake.actionOwnerPathFromFile
import com.daveme.chocolateCakePHP.files.findRelativeFile
import com.daveme.chocolateCakePHP.pluginPrefixOf
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile

/**
 * Where a template key is under a templates directory.
 */
sealed interface TemplateAnchor {
    /**
     * Whether the key comes from the default path, which applies when the code sets no template
     * path.
     */
    val fromDefaultPath: Boolean

    /**
     * Under the template path [path], spelled with a trailing slash.
     */
    data class UnderPath(val path: String, override val fromDefaultPath: Boolean) : TemplateAnchor

    /**
     * At the templates root, because the template path is the controller's name.
     */
    data class ByRootRule(override val fromDefaultPath: Boolean) : TemplateAnchor

    /**
     * At the templates root, because the name starts with a slash.
     */
    object ByLeadingSlash : TemplateAnchor {
        override val fromDefaultPath = false
    }

    /**
     * At the templates root, because the name starts with a dot.
     */
    object ByLeadingDot : TemplateAnchor {
        override val fromDefaultPath = false
    }
}

/**
 * A path under a templates directory, without the extension, that a template name can have, with
 * the plugin its prefix names. [written] is the key before its `.`, `..` and empty parts were
 * resolved.
 */
data class TemplateKey(
    val key: String,
    val plugin: String?,
    val anchor: TemplateAnchor,
    val written: String = key,
) {

    /**
     * The key of the data view file of this template for [extension], or null when it has none.
     * The subdirectory goes after the template path, or before the whole key by the root rule.
     */
    fun dataViewKey(extension: String, conventions: ViewConventions): String? =
        when (anchor) {
            is TemplateAnchor.UnderPath -> resolveTemplateKey(anchor.path + extension + "/" + written.removePrefix(anchor.path))
            is TemplateAnchor.ByRootRule -> if (conventions == ViewConventions.CakeTwo) null else resolveTemplateKey("$extension/$written")
            TemplateAnchor.ByLeadingSlash, TemplateAnchor.ByLeadingDot -> null
        }
}

/**
 * The paths under a templates directory that the template name [name] given in code can have in
 * [context], the default last.
 *
 * A name with a slash that is in a plugin, by its prefix or by the context, is at the templates root
 * for a template path equal to the controller's name, compared as written. The parts of each path are
 * resolved after that, and a path above the templates directory is left out.
 */
fun templateKeysOf(name: String, context: TemplateContext, settings: Settings): List<TemplateKey> =
    unresolvedTemplateKeysOf(name, context, settings)
        .mapNotNull { key -> resolveTemplateKey(key.key)?.let { key.copy(key = it) } }

/**
 * The keys [templateKeysOf] gives, before the parts of their paths are resolved, with those that
 * are above the templates directory.
 */
internal fun unresolvedTemplateKeysOf(name: String, context: TemplateContext, settings: Settings): List<TemplateKey> {
    val prefix = settings.pluginPrefixOf(name)
    val plugin = prefix?.pluginName
    val rest = prefix?.rest ?: name
    val dotRooted = context.conventions.dotRootedPath(rest)
    return if (dotRooted != null) {
        listOf(TemplateKey(dotRooted, plugin, TemplateAnchor.ByLeadingDot))
    } else if (rest.startsWith('/')) {
        listOf(TemplateKey(rest.substring(1), plugin, TemplateAnchor.ByLeadingSlash))
    } else {
        val inflected = inflectedTemplateName(rest)
        val followsRootRule = (plugin ?: context.plugin) != null && rest.contains('/') && context.controllerName != null
        fun isControllerName(path: String) = followsRootRule && path == context.controllerName
        context.templatePaths.map { path ->
            if (isControllerName(path))
                TemplateKey(inflected, plugin, TemplateAnchor.ByRootRule(fromDefaultPath = false))
            else
                TemplateKey(joinTemplateKey(path, inflected), plugin,
                    TemplateAnchor.UnderPath(joinTemplateKey(path).let { if (it.isEmpty()) "" else "$it/" }, fromDefaultPath = false))
        } + if (isControllerName(context.defaultPath.removeSuffix("/")))
            TemplateKey(inflected, plugin, TemplateAnchor.ByRootRule(fromDefaultPath = true))
        else
            TemplateKey(context.defaultPath + inflected, plugin, TemplateAnchor.UnderPath(context.defaultPath, fromDefaultPath = true))
    }
}

/**
 * Where the templates named in a controller or cell class are looked for: in the class's plugin,
 * then the app, in each kind of templates directory the class can render from.
 */
class ClassTemplateLookup private constructor(
    val project: Project,
    private val settings: Settings,
    private val projectDir: VirtualFile,
    private val conventions: ViewConventions,
    private val plugin: String?,
    private val templatesDirConventions: List<ViewConventions>,
    val ownerPath: ActionOwnerPath,
) {
    /**
     * The context of a name given in the class, when the view builder can have any of
     * [templatePaths].
     */
    fun context(templatePaths: List<String> = emptyList()): TemplateContext =
        TemplateContext(conventions, plugin, templatePaths, ownerPath.defaultTemplatePath, (ownerPath as? ControllerPath)?.name)

    /**
     * Where the template [key] is looked for, or null when it is looked for nowhere. A key with a
     * plugin is looked for in that plugin, and never in the class's own.
     */
    fun resolution(key: TemplateKey): ViewCallResolution? =
        templatesDirConventions.mapNotNull { dirConventions -> resolution(dirConventions, key.key, key.plugin) }
            .reduceOrNull { a, b -> a + b }

    /**
     * Where the data views of the template [key] are looked for, one for each data view extension,
     * or none for a cell.
     */
    fun dataViewResolutions(key: TemplateKey): List<Pair<String, ViewCallResolution>> =
        if (ownerPath is CellPath)
            emptyList()
        else
            settings.dataViewExtensions.mapNotNull { extension ->
                templatesDirConventions.mapNotNull { dirConventions ->
                    key.dataViewKey(extension, dirConventions)?.let { resolution(dirConventions, it, key.plugin) }
                }.reduceOrNull { a, b -> a + b }?.let { extension to it }
            }

    /**
     * Whether one of the template names [names] with the plugin prefix [prefix], or with none when
     * null, has the data view [dataViewKey], by [conventions].
     */
    fun hasDataView(names: MethodTemplateNames, prefix: String?, dataViewKey: String, conventions: ViewConventions): Boolean =
        ownerPath !is CellPath && templateKeysOf(names, settings).any { key ->
            key.plugin == prefix && settings.dataViewExtensions.any { key.dataViewKey(it, conventions) == dataViewKey }
        }

    private fun resolution(dirConventions: ViewConventions, key: String, keyPlugin: String?): ViewCallResolution {
        val roots = TemplateRoots(project, settings, dirConventions)
        val paths = TemplateRootPaths(projectDir, addViewFilenameExtension(dirConventions, key, settings, convertCase = false))
        return roots.lookUp(dirConventions, listOfNotNull(keyPlugin ?: plugin), listOf(paths), paths,
            createInApp = true, notFallingBackTo = listOfNotNull(plugin))
    }

    companion object {
        /**
         * The lookup of the controller or cell class in [file], or null when [file] holds no such
         * class or the class has no templates directory to render from.
         */
        fun of(project: Project, settings: Settings, file: PsiFile): ClassTemplateLookup? {
            val virtualFile = file.originalFile.virtualFile ?: return null
            val ownerPath = actionOwnerPathFromFile(project, settings, virtualFile) ?: return null
            val projectDir = project.guessProjectDir() ?: return null
            // A plugin with no templates directory of its own still renders from the app's:
            val templatesDirConventions = mainTemplatesDirsOfSourceFile(settings, file.originalFile).ifEmpty { appTemplatesDirs(settings) }
                .map { it.conventions }
                .ifEmpty { return null }
            val conventions = ViewConventions.ofRenderingFile(project, settings, virtualFile)
            val plugin = conventions.pluginOf(virtualFile, projectDir, settings)
            return ClassTemplateLookup(project, settings, projectDir, conventions, plugin, templatesDirConventions, ownerPath)
        }
    }
}

/**
 * Where a template is looked for from code outside a view file, such as a helper: in [plugin]
 * when the name's prefix names one, then the app, in each kind of templates directory [file]
 * can render from. [keyOf] gives the template's path under a templates directory, by its
 * conventions.
 */
fun outsideViewResolution(
    project: Project,
    settings: Settings,
    file: PsiFile,
    plugin: String?,
    keyOf: (ViewConventions) -> String,
): ViewCallResolution? {
    val projectDir = project.guessProjectDir() ?: return null
    val templatesDirConventions = mainTemplatesDirsOfSourceFile(settings, file.originalFile).ifEmpty { appTemplatesDirs(settings) }
        .map { it.conventions }
        .ifEmpty { return null }
    return templatesDirConventions.mapNotNull { dirConventions ->
        val key = resolveTemplateKey(keyOf(dirConventions)) ?: return@mapNotNull null
        val roots = TemplateRoots(project, settings, dirConventions)
        val paths = TemplateRootPaths(projectDir, addViewFilenameExtension(dirConventions, key, settings, convertCase = false))
        roots.lookUp(dirConventions, listOfNotNull(plugin), listOf(paths), paths, createInApp = true)
    }.reduceOrNull { a, b -> a + b }
}

/**
 * The templates directories of the app that a controller or cell in [file] belongs to.
 */
private fun mainTemplatesDirsOfSourceFile(settings: Settings, file: PsiFile): List<TemplatesDir> {
    val topSourceDirectory = topSourceDirectoryFromSourceFile(settings, file) ?: return emptyList()
    return mainTemplatesDirs(settings, topSourceDirectory)
}

private fun appTemplatesDirs(settings: Settings): List<TemplatesDir> {
    val root = settings.rootDirectory ?: return emptyList()
    val topDirectories = listOfNotNull(
        if (settings.cakeThreeOrLaterEnabled) findRelativeFile(root, settings.appDirectory)?.let(::SrcDirectory) else null,
        if (settings.cakeTwoEnabled) findRelativeFile(root, settings.cakeTwoAppDirectory)?.let(::AppDirectory) else null,
    )
    return topDirectories.firstNotNullOfOrNull { topDir -> mainTemplatesDirs(settings, topDir).ifEmpty { null } }.orEmpty()
}

/**
 * The files a method's template names reach, with the places each can be created at.
 */
data class ActionViewFiles(val files: List<PsiFile>, val locations: ViewFileLocations)

/**
 * The keys of the template names [names], the default first: an action's own template, then the
 * names its calls give, then an action's own template under each template path.
 */
fun ClassTemplateLookup.templateKeysOf(names: MethodTemplateNames, settings: Settings): List<TemplateKey> {
    fun keysOf(name: GivenTemplateName) = templateKeysOf(name.name, context(name.templatePaths), settings)
    val actionKeys = names.actionName?.let(::keysOf).orEmpty()
    val actionDefault = actionKeys.filter { it.anchor.fromDefaultPath }
    return actionDefault + names.names.flatMap(::keysOf) + (actionKeys - actionDefault.toSet())
}

/**
 * The files the template names [names] reach and where each can be created: the default name,
 * the others, and for a controller the data view of each name for each data view extension. An action's own template is the default, and under each template path after the
 * other names.
 */
fun ClassTemplateLookup.actionViewFiles(settings: Settings, names: MethodTemplateNames): ActionViewFiles? {
    val keys = templateKeysOf(names, settings)
    val defaultKey = keys.firstOrNull() ?: return null
    val defaultResolution = resolution(defaultKey) ?: return null
    val others = keys.drop(1).mapNotNull { key -> resolution(key)?.let { key to it } }
    val dataViews = keys.flatMap { dataViewResolutions(it) }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, resolutions) -> resolutions.reduce { a, b -> a + b } }
        .toList()

    val defaultLabel = names.actionName?.name ?: labelOf(defaultKey)
    val defaultLocations = labelled(defaultResolution, "Default", defaultLabel)
    if (defaultLocations.isEmpty()) {
        return null
    }
    val otherLocations = defaultLocations.drop(1) +
        others.flatMap { (key, resolution) -> labelOf(key).let { labelled(resolution, it, it) } }
    val dataViewLocations = dataViews.flatMap { (extension, resolution) ->
        resolution.createLocations.map { it.copy(label = extension.uppercase()) }
    }
    val files = (listOf(defaultResolution) + others.map { it.second } + dataViews.map { it.second })
        .flatMap { it.files(project) }
        .distinct()
    return ActionViewFiles(files, ViewFileLocations(defaultLocations.take(1), otherLocations, dataViewLocations))
}

// A key under the default path by its name there, and any other by its path from the templates root:
/**
 * A template name a controller or cell gives, with the files it reaches and the places it can
 * be created at, the default first.
 */
data class ControllerTemplateName(
    val literal: TemplateNameLiteral,
    val files: List<PsiFile>,
    val createLocations: List<ViewFileLocation>,
)

/**
 * The template names [call] gives in a controller or cell, each looked up on its own: a
 * `$this->render()` call, a `setTemplate()` call on the view builder, or a `$this->view`
 * assignment.
 */
fun controllerTemplateNames(project: Project, settings: Settings, call: PsiElement): List<ControllerTemplateName> {
    val file = call.containingFile?.originalFile ?: return emptyList()
    val lookup = ClassTemplateLookup.of(project, settings, file) ?: return emptyList()
    val (expression, paths) = templateExpressionOf(call) ?: return emptyList()
    val context = lookup.context(paths)
    return templateNameLiterals(expression).mapNotNull { literal ->
        val keys = templateKeysOf(literal.name, context, settings)
        val resolutions = keys.mapNotNull { lookup.resolution(it) }.ifEmpty { null } ?: return@mapNotNull null
        // A data view of the name renders in its place:
        val dataViews = keys.flatMap { key -> lookup.dataViewResolutions(key).map { it.second } }
        ControllerTemplateName(
            literal,
            (resolutions + dataViews).flatMap { it.files(project) }.distinct(),
            resolutions.flatMap { it.createLocations }.distinctBy { it.fullPath },
        )
    }
}

private fun labelOf(key: TemplateKey): String {
    val anchor = key.anchor
    return if (anchor is TemplateAnchor.UnderPath && anchor.fromDefaultPath && key.key.startsWith(anchor.path))
        key.key.removePrefix(anchor.path)
    else
        "/" + key.key
}

// The template's name, or the full path when one name can be created in several places:
private fun labelled(resolution: ViewCallResolution, label: String, altLabel: String): List<ViewFileLocation> {
    val paths = resolution.createLocations
    return if (paths.size > 1)
        paths.map { it.copy(label = it.fullPath, altLabel = it.fullPath) }
    else
        paths.map { it.copy(label = label, altLabel = altLabel) }
}
