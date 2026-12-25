package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.cake.ActionOwnerPath
import com.daveme.chocolateCakePHP.cake.AnchoredTemplateKey
import com.daveme.chocolateCakePHP.cake.AppDirectory
import com.daveme.chocolateCakePHP.cake.CellPath
import com.daveme.chocolateCakePHP.cake.ControllerPath
import com.daveme.chocolateCakePHP.cake.SrcDirectory
import com.daveme.chocolateCakePHP.cake.TemplateAnchor
import com.daveme.chocolateCakePHP.cake.TemplateContext
import com.daveme.chocolateCakePHP.cake.TemplateNameLiteral
import com.daveme.chocolateCakePHP.cake.TemplatesDir
import com.daveme.chocolateCakePHP.cake.TopSourceDirectory
import com.daveme.chocolateCakePHP.cake.ViewConventions
import com.daveme.chocolateCakePHP.cake.actionOwnerPathFromFile
import com.daveme.chocolateCakePHP.cake.addViewFilenameExtension
import com.daveme.chocolateCakePHP.cake.mainTemplatesDirs
import com.daveme.chocolateCakePHP.cake.resolveTemplateKey
import com.daveme.chocolateCakePHP.cake.templateKeysOf
import com.daveme.chocolateCakePHP.cake.templateNameLiterals
import com.daveme.chocolateCakePHP.cake.topSourceDirectoryFromSourceFile
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.findRelativeFile
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile

/**
 * Where the data view of a template for the data view extension [extension] is looked for.
 */
data class DataViewResolution(val extension: String, val resolution: ViewCallResolution)

/**
 * Where the templates named in a controller or cell class are looked for: in the class's plugin,
 * then the app, in each kind of templates directory the class can render from.
 */
class ClassTemplateLookup private constructor(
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
        TemplateContext(
            conventions,
            plugin,
            templatePaths,
            ownerPath.defaultTemplatePath,
            (ownerPath as? ControllerPath)?.name,
        )

    /**
     * Where the template [anchoredKey] is looked for, or null when it is looked for nowhere. A key with a
     * plugin is looked for in that plugin, and never in the class's own.
     */
    fun resolution(anchoredKey: AnchoredTemplateKey): ViewCallResolution? =
        templatesDirConventions
            .mapNotNull { dirConventions -> resolution(dirConventions, anchoredKey.key, anchoredKey.plugin) }
            .reduceOrNull { a, b -> a + b }

    /**
     * Where the data views of the template [anchoredKey] are looked for, one for each data view extension,
     * or none for a cell.
     */
    fun dataViewResolutions(anchoredKey: AnchoredTemplateKey): List<DataViewResolution> =
        if (ownerPath is CellPath) {
            emptyList()
        } else {
            settings.dataViewExtensions.mapNotNull { extension ->
                templatesDirConventions.mapNotNull { dirConventions ->
                    anchoredKey.dataViewKey(extension, dirConventions)
                        ?.let { resolution(dirConventions, it, anchoredKey.plugin) }
                }.reduceOrNull { a, b -> a + b }?.let { DataViewResolution(extension, it) }
            }
        }

    /**
     * Whether one of the template names [names] with the plugin prefix [prefix], or with none when
     * null, has the data view [dataViewKey], by [conventions].
     */
    fun hasDataView(
        names: MethodTemplateNames,
        prefix: String?,
        dataViewKey: String,
        conventions: ViewConventions,
    ): Boolean =
        ownerPath !is CellPath && templateKeysOf(names, settings).any { anchoredKey ->
            anchoredKey.plugin == prefix &&
                settings.dataViewExtensions.any { anchoredKey.dataViewKey(it, conventions) == dataViewKey }
        }

    private fun resolution(dirConventions: ViewConventions, key: String, keyPlugin: String?): ViewCallResolution {
        val roots = TemplateRoots(settings, dirConventions)
        val templatePath = addViewFilenameExtension(dirConventions, key, settings, convertCase = false)
        val paths = TemplateRootPaths(projectDir, templatePath)
        return roots.lookUp(
            dirConventions,
            listOfNotNull(keyPlugin ?: plugin),
            listOf(paths),
            paths,
            createInApp = true,
            notFallingBackTo = listOfNotNull(plugin),
        )
    }

    companion object {
        /**
         * The lookup of the controller or cell class in [file], or null when [file] holds no such
         * class or the class has no templates directory to render from.
         */
        fun of(settings: Settings, file: PsiFile): ClassTemplateLookup? {
            val virtualFile = file.originalFile.virtualFile ?: return null
            val ownerPath = actionOwnerPathFromFile(settings, virtualFile) ?: return null
            val projectDir = settings.project.guessProjectDir() ?: return null
            val templatesDirConventions = templatesDirsOfSourceFile(settings, file.originalFile)
                .map { it.conventions }
                .ifEmpty { return null }
            val conventions = ViewConventions.ofRenderingFile(settings, virtualFile)
            val plugin = conventions.pluginOf(virtualFile, projectDir, settings)
            return ClassTemplateLookup(
                settings,
                projectDir,
                conventions,
                plugin,
                templatesDirConventions,
                ownerPath,
            )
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
    settings: Settings,
    file: PsiFile,
    plugin: String?,
    keyOf: (ViewConventions) -> String,
): ViewCallResolution? {
    val projectDir = settings.project.guessProjectDir() ?: return null
    val templatesDirConventions = templatesDirsOfSourceFile(settings, file.originalFile)
        .map { it.conventions }
        .ifEmpty { return null }
    return templatesDirConventions.mapNotNull { dirConventions ->
        val key = resolveTemplateKey(keyOf(dirConventions)) ?: return@mapNotNull null
        val roots = TemplateRoots(settings, dirConventions)
        val templatePath = addViewFilenameExtension(dirConventions, key, settings, convertCase = false)
        val paths = TemplateRootPaths(projectDir, templatePath)
        roots.lookUp(dirConventions, listOfNotNull(plugin), listOf(paths), paths, createInApp = true)
    }.reduceOrNull { a, b -> a + b }
}

/**
 * The templates directories the class in [file] renders from: those of the app or plugin it
 * belongs to, or the app's of the same version when that has none.
 */
private fun templatesDirsOfSourceFile(settings: Settings, file: PsiFile): List<TemplatesDir> {
    val topSourceDirectory = topSourceDirectoryFromSourceFile(settings, file)
    return topSourceDirectory?.let(::mainTemplatesDirs).orEmpty()
        .ifEmpty { appTemplatesDirs(settings, topSourceDirectory) }
}

/**
 * The templates directories of the app of the version [topSourceDirectory] is of, or of the first
 * enabled version that has any when it is null.
 */
private fun appTemplatesDirs(settings: Settings, topSourceDirectory: TopSourceDirectory?): List<TemplatesDir> {
    val root = settings.rootDirectory ?: return emptyList()
    val topDirectories = listOfNotNull(
        if (settings.cakeThreeOrLaterEnabled && topSourceDirectory !is AppDirectory) {
            findRelativeFile(root, settings.appDirectory)?.let(::SrcDirectory)
        } else {
            null
        },
        if (settings.cakeTwoEnabled && topSourceDirectory !is SrcDirectory) {
            findRelativeFile(root, settings.cakeTwoAppDirectory)?.let(::AppDirectory)
        } else {
            null
        },
    )
    return topDirectories.firstNotNullOfOrNull { topDir -> mainTemplatesDirs(topDir).ifEmpty { null } }.orEmpty()
}

/**
 * The files a method's template names reach, with the places each can be created at.
 */
data class ActionViewFiles(val files: List<PsiFile>, val locations: ViewFileLocations)

/**
 * The keys of the template names [names], the default first: an action's own template, then the
 * names its calls give, then an action's own template under each template path.
 */
fun ClassTemplateLookup.templateKeysOf(names: MethodTemplateNames, settings: Settings): List<AnchoredTemplateKey> {
    fun keysOf(name: GivenTemplateName) = templateKeysOf(name.name, context(name.templatePaths), settings)
    val actionAnchoredKeys = names.actionName?.let(::keysOf).orEmpty()
    val actionDefault = actionAnchoredKeys.filter { it.anchor.fromDefaultPath }
    return actionDefault + names.names.flatMap(::keysOf) + (actionAnchoredKeys - actionDefault.toSet())
}

/**
 * The files the template names [names] reach and where each can be created: the default name, the others,
 * and for a controller the data view of each name for each data view extension. An action's own template
 * is the default, and under each template path after the other names.
 */
fun ClassTemplateLookup.actionViewFiles(settings: Settings, names: MethodTemplateNames): ActionViewFiles? {
    val anchoredKeys = templateKeysOf(names, settings)
    val defaultAnchoredKey = anchoredKeys.firstOrNull() ?: return null
    val defaultResolution = resolution(defaultAnchoredKey) ?: return null
    val others = anchoredKeys.drop(1)
        .mapNotNull { anchoredKey -> resolution(anchoredKey)?.let { anchoredKey to it } }
    val dataViews = anchoredKeys.flatMap { dataViewResolutions(it) }
        .groupBy({ it.extension }, { it.resolution })
        .mapValues { (_, resolutions) -> resolutions.reduce { a, b -> a + b } }

    val defaultLabel = names.actionName?.name ?: labelOf(defaultAnchoredKey)
    val defaultLocations = labelled(defaultResolution, "Default", defaultLabel)
    if (defaultLocations.isEmpty()) {
        return null
    }
    val otherLocations = defaultLocations.drop(1) +
        others.flatMap { (anchoredKey, resolution) -> labelOf(anchoredKey).let { labelled(resolution, it, it) } }
    val dataViewLocations = dataViews.flatMap { (extension, resolution) ->
        resolution.createLocations.map { it.copy(label = extension.uppercase()) }
    }
    val files = (listOf(defaultResolution) + others.map { (_, resolution) -> resolution } + dataViews.values)
        .flatMap { it.files(settings.project) }
        .distinct()
    return ActionViewFiles(files, ViewFileLocations(defaultLocations.take(1), otherLocations, dataViewLocations))
}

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
fun controllerTemplateNames(settings: Settings, call: PsiElement): List<ControllerTemplateName> {
    val file = call.containingFile?.originalFile ?: return emptyList()
    val lookup = ClassTemplateLookup.of(settings, file) ?: return emptyList()
    val (expression, paths) = templateExpressionOf(call) ?: return emptyList()
    val context = lookup.context(paths)
    return templateNameLiterals(expression).mapNotNull { literal ->
        val anchoredKeys = templateKeysOf(literal.name, context, settings)
        val resolutions = anchoredKeys.mapNotNull { lookup.resolution(it) }.ifEmpty { null }
            ?: return@mapNotNull null
        // A data view of the name renders in its place:
        val dataViews = anchoredKeys.flatMap { anchoredKey ->
            lookup.dataViewResolutions(anchoredKey).map { it.resolution }
        }
        ControllerTemplateName(
            literal,
            (resolutions + dataViews).flatMap { it.files(settings.project) }.distinct(),
            resolutions.flatMap { it.createLocations }.distinctBy { it.fullPath },
        )
    }
}

// A key under the default path by its name there, and any other by its path from the templates root:
private fun labelOf(anchoredKey: AnchoredTemplateKey): String {
    val anchor = anchoredKey.anchor
    return if (
        anchor is TemplateAnchor.UnderPath &&
        anchor.fromDefaultPath &&
        anchoredKey.key.startsWith(anchor.path)
    ) {
        anchoredKey.key.removePrefix(anchor.path)
    } else {
        "/" + anchoredKey.key
    }
}

// The template's name, or the full path when one name can be created in several places:
private fun labelled(resolution: ViewCallResolution, label: String, altLabel: String): List<ViewFileLocation> {
    val paths = resolution.createLocations
    return if (paths.size > 1) {
        paths.map { it.copy(label = it.fullPath, altLabel = it.fullPath) }
    } else {
        paths.map { it.copy(label = label, altLabel = altLabel) }
    }
}
