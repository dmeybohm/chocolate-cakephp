package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.ActionName
import com.daveme.chocolateCakePHP.cake.ActionNames
import com.daveme.chocolateCakePHP.cake.AllTemplatePaths
import com.daveme.chocolateCakePHP.cake.AllViewPaths
import com.daveme.chocolateCakePHP.cake.AppDirectory
import com.daveme.chocolateCakePHP.cake.SrcDirectory
import com.daveme.chocolateCakePHP.cake.allTemplatePathsFromTopSourceDirectory
import com.daveme.chocolateCakePHP.cake.CellPath
import com.daveme.chocolateCakePHP.cake.ControllerPath
import com.daveme.chocolateCakePHP.cake.TemplatesDir
import com.daveme.chocolateCakePHP.cake.ViewPath
import com.daveme.chocolateCakePHP.cake.ViewOwnerPath
import com.daveme.chocolateCakePHP.cake.addViewFilenameExtension
import com.daveme.chocolateCakePHP.cake.inflectedTemplateName
import com.daveme.chocolateCakePHP.cake.templateNamesUnderPaths
import com.daveme.chocolateCakePHP.cake.viewOwnerPathFromFile
import com.daveme.chocolateCakePHP.controller.allTemplatePathsOfSourceFile
import com.daveme.chocolateCakePHP.camelCaseToUnderscore
import com.daveme.chocolateCakePHP.findRelativeFile
import com.daveme.chocolateCakePHP.joinViewPath
import com.daveme.chocolateCakePHP.pluginPrefixOf
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiFile

/**
 * What a view knows, when it renders, of where a template name it is given is.
 */
data class TemplateContext(
    /**
     * The plugin of the class or view file, or null for the app.
     */
    val plugin: String?,
    /**
     * The template paths the code can have set, as written, the last one first.
     */
    val templatePaths: List<String>,
    /**
     * The path a relative name is under when no template path is set, such as `Movie/`.
     */
    val defaultPath: String,
    /**
     * The name of the controller, which a template path is compared with, or null outside a
     * controller.
     */
    val controllerName: String? = null,
)

/**
 * Where a template key is under a templates directory.
 */
sealed interface TemplateAnchor {
    /**
     * Under the template path [path], spelled with a trailing slash, which is the default path
     * when [isDefault].
     */
    data class UnderPath(val path: String, val isDefault: Boolean) : TemplateAnchor

    /**
     * At the templates root, because the template path is the controller's name.
     */
    object ByRootRule : TemplateAnchor

    /**
     * At the templates root, because the name starts with a slash.
     */
    object ByLeadingSlash : TemplateAnchor
}

/**
 * A path under a templates directory, without the extension, that a template name can have, with
 * the plugin its prefix names.
 */
data class TemplateKey(val key: String, val plugin: String?, val anchor: TemplateAnchor) {

    /**
     * The key of the data view file of this template for [extension], or null when it has none.
     * A name with no plugin prefix puts the subdirectory before the last part of the key.
     */
    fun dataViewKey(extension: String, structure: TemplateDirStructure): String? =
        when {
            plugin == null -> dataViewKeyOf(key, extension)
            anchor is TemplateAnchor.UnderPath -> anchor.path + extension + "/" + key.removePrefix(anchor.path)
            anchor is TemplateAnchor.ByRootRule && structure != TemplateDirStructure.CakeTwo -> "$extension/$key"
            else -> null
        }
}

/**
 * The paths under a templates directory that the template name [name] given in code can have in
 * [context], the default last.
 *
 * A name with a slash and a plugin prefix is at the templates root for a template path equal to the
 * controller's name, compared as written.
 */
fun templateKeysOf(name: String, context: TemplateContext, settings: Settings): List<TemplateKey> {
    val prefix = settings.pluginPrefixOf(name)
    val plugin = prefix?.pluginName
    val rest = prefix?.rest ?: name
    val keys = if (rest.startsWith('/')) {
        listOf(TemplateKey(rest.substring(1), plugin, TemplateAnchor.ByLeadingSlash))
    } else {
        val inflected = inflectedTemplateName(rest)
        val followsRootRule = plugin != null && rest.contains('/') && context.controllerName != null
        fun isControllerName(path: String) = followsRootRule && path == context.controllerName
        context.templatePaths.map { path ->
            if (isControllerName(path))
                TemplateKey(inflected, plugin, TemplateAnchor.ByRootRule)
            else
                TemplateKey(joinViewPath(path, inflected), plugin,
                    TemplateAnchor.UnderPath(joinViewPath(path).let { if (it.isEmpty()) "" else "$it/" }, isDefault = false))
        } + if (isControllerName(context.defaultPath.removeSuffix("/")))
            TemplateKey(inflected, plugin, TemplateAnchor.ByRootRule)
        else
            TemplateKey(context.defaultPath + inflected, plugin, TemplateAnchor.UnderPath(context.defaultPath, isDefault = true))
    }
    return keys.filter { it.key.isNotEmpty() && !it.key.endsWith('/') }
}

/**
 * The path under a templates directory of a template name as CakePHP looks it up, which is
 * under [defaultPath] unless it starts with a slash.
 */
fun templateKeyOf(renderedName: String, defaultPath: String): String =
    if (renderedName.startsWith('/')) renderedName.substring(1) else defaultPath + renderedName

/**
 * The key of the data view file for [extension] of the template [key], in a subdirectory of the
 * template's directory named for the extension.
 */
fun dataViewKeyOf(key: String, extension: String): String {
    val directory = key.substringBeforeLast('/', "")
    val name = key.substringAfterLast('/')
    return listOf(directory, extension, name).filter { it.isNotEmpty() }.joinToString("/")
}

/**
 * Where the templates named in a controller or cell class are looked for: in the class's plugin,
 * then the app, in each kind of templates directory the class can render from.
 */
class ClassTemplateLookup private constructor(
    val project: Project,
    private val settings: Settings,
    private val projectDir: VirtualFile,
    private val plugin: String?,
    private val kinds: List<TemplatesDir>,
    val ownerPath: ViewOwnerPath,
) {
    /**
     * The context of a name given in the class, when the view builder can have any of
     * [templatePaths].
     */
    fun context(templatePaths: List<String> = emptyList()): TemplateContext =
        TemplateContext(plugin, templatePaths, ownerPath.viewPath, (ownerPath as? ControllerPath)?.name)

    /**
     * Where the template [key] is looked for, or null when it is looked for nowhere. A key with a
     * plugin is looked for in that plugin, and never in the class's own.
     */
    fun resolution(key: TemplateKey): ViewCallResolution? =
        kinds.mapNotNull { kind -> resolution(kind, key.key, key.plugin) }.reduceOrNull { a, b -> a + b }

    /**
     * Where the data views of the template [key] are looked for, one for each data view extension,
     * or none for a cell.
     */
    fun resolution(key: String): ViewCallResolution? = resolution(TemplateKey(key, null, TemplateAnchor.ByLeadingSlash))

    fun dataViewResolutions(key: String): List<Pair<String, ViewCallResolution>> =
        dataViewResolutions(TemplateKey(key, null, TemplateAnchor.ByLeadingSlash))

    fun dataViewResolutions(key: TemplateKey): List<Pair<String, ViewCallResolution>> =
        if (ownerPath is CellPath)
            emptyList()
        else
            settings.dataViewExtensions.mapNotNull { extension ->
                kinds.mapNotNull { kind ->
                    key.dataViewKey(extension, TemplateDirStructure.of(kind))?.let { resolution(kind, it, key.plugin) }
                }.reduceOrNull { a, b -> a + b }?.let { extension to it }
            }

    private fun resolution(kind: TemplatesDir, key: String, keyPlugin: String?): ViewCallResolution {
        val roots = TemplateRoots(project, settings, kind)
        val paths = TemplateRootPaths(projectDir, addViewFilenameExtension(kind, key, settings, convertCase = false))
        return roots.lookUp(TemplateDirStructure.of(kind), listOfNotNull(keyPlugin ?: plugin), listOf(paths), paths,
            createInApp = true, notFallingBackTo = listOfNotNull(plugin))
    }

    companion object {
        /**
         * The lookup of the controller or cell class in [file], or null when [file] holds no such
         * class or the class has no templates directory to render from.
         */
        fun of(project: Project, settings: Settings, file: PsiFile): ClassTemplateLookup? {
            val virtualFile = file.originalFile.virtualFile ?: return null
            val ownerPath = viewOwnerPathFromFile(project, settings, virtualFile) ?: return null
            val projectDir = project.guessProjectDir() ?: return null
            // A plugin with no templates directory of its own still renders from the app's:
            val kinds = (allTemplatePathsOfSourceFile(project, settings, file.originalFile) ?: appTemplatePaths(project, settings))
                ?.mainTemplatePaths?.map { it.templatesDir }
                ?: return null
            val plugin = TemplateDirStructure.pluginOfClassFile(project, settings, virtualFile)
            return ClassTemplateLookup(project, settings, projectDir, plugin, kinds, ownerPath)
        }
    }
}

/**
 * Where a template is looked for from code outside a view file, such as a helper: in [plugin]
 * when the name's prefix names one, then the app, in each kind of templates directory [file]
 * can render from. [keyOf] gives the template's path under a templates directory of each kind.
 */
fun outsideViewResolution(
    project: Project,
    settings: Settings,
    file: PsiFile,
    plugin: String?,
    keyOf: (TemplatesDir) -> String,
): ViewCallResolution? {
    val projectDir = project.guessProjectDir() ?: return null
    val kinds = (allTemplatePathsOfSourceFile(project, settings, file.originalFile) ?: appTemplatePaths(project, settings))
        ?.mainTemplatePaths?.map { it.templatesDir }
        ?: return null
    return kinds.map { kind ->
        val roots = TemplateRoots(project, settings, kind)
        val paths = TemplateRootPaths(projectDir, addViewFilenameExtension(kind, keyOf(kind), settings, convertCase = false))
        roots.lookUp(TemplateDirStructure.of(kind), listOfNotNull(plugin), listOf(paths), paths, createInApp = true)
    }.reduceOrNull { a, b -> a + b }
}

private fun appTemplatePaths(project: Project, settings: Settings): AllTemplatePaths? {
    val root = settings.rootDirectory ?: return null
    val topDirectories = listOfNotNull(
        if (settings.cake3Enabled) findRelativeFile(root, settings.appDirectory)?.let(::SrcDirectory) else null,
        if (settings.cake2Enabled) findRelativeFile(root, settings.cake2AppDirectory)?.let(::AppDirectory) else null,
    )
    return topDirectories.firstNotNullOfOrNull { allTemplatePathsFromTopSourceDirectory(project, settings, it) }
}

/**
 * The files a method's template names reach, with the places each can be created at.
 */
data class ActionViewFiles(val files: List<PsiFile>, val allViewPaths: AllViewPaths)

/**
 * The files [actionNames] reach and where each can be created: the default name, the others,
 * and for a controller the data view of the default name for each data view extension.
 * [convertDefaultCase] underscores the default name, as for an action's own template.
 */
fun ClassTemplateLookup.actionViewFiles(
    settings: Settings,
    actionNames: ActionNames,
    convertDefaultCase: Boolean,
): ActionViewFiles? {
    val default = actionNames.defaultActionName
    val defaultName = if (convertDefaultCase) default.pathPrefix + default.name.camelCaseToUnderscore() else default.path
    val defaultKey = templateKeyOf(defaultName, ownerPath.viewPath)
    val defaultResolution = resolution(defaultKey) ?: return null
    val others = actionNames.otherActionNames.mapNotNull { actionName ->
        resolution(templateKeyOf(actionName.path, ownerPath.viewPath))?.let { actionName to it }
    }
    val dataViews = dataViewResolutions(defaultKey)

    val defaultPaths = labelled(defaultResolution, "Default", default.path)
    if (defaultPaths.isEmpty()) {
        return null
    }
    val otherPaths = defaultPaths.drop(1) +
        others.flatMap { (actionName, resolution) -> labelled(resolution, actionName.path, actionName.path) }
    val dataViewPaths = dataViews.flatMap { (extension, resolution) ->
        resolution.createPaths.map { it.copy(label = extension.uppercase()) }
    }
    val files = (listOf(defaultResolution) + others.map { it.second } + dataViews.map { it.second })
        .flatMap { it.files(project) }
        .distinct()
    return ActionViewFiles(files, AllViewPaths(defaultPaths.take(1), otherPaths, dataViewPaths))
}

// The template's name, or the full path when one name can be created in several places:
private fun labelled(resolution: ViewCallResolution, label: String, altLabel: String): List<ViewPath> {
    val paths = resolution.createPaths
    return if (paths.size > 1)
        paths.map { it.copy(label = it.fullPath, altLabel = it.fullPath) }
    else
        paths.map { it.copy(label = label, altLabel = altLabel) }
}
