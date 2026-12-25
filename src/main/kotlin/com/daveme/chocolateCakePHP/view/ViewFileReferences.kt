package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.cake.TemplateAnchor
import com.daveme.chocolateCakePHP.cake.TemplateContext
import com.daveme.chocolateCakePHP.cake.TemplatePath
import com.daveme.chocolateCakePHP.cake.ViewConventions
import com.daveme.chocolateCakePHP.cake.ViewFile
import com.daveme.chocolateCakePHP.cake.actionOwnerKindOf
import com.daveme.chocolateCakePHP.cake.controllerPathFromControllerFile
import com.daveme.chocolateCakePHP.cake.isActionMethod
import com.daveme.chocolateCakePHP.cake.isInConfiguredPlugin
import com.daveme.chocolateCakePHP.cake.templateKeysOf
import com.daveme.chocolateCakePHP.cake.templatesDirOfViewFile
import com.daveme.chocolateCakePHP.cake.viewFileOf
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.viewfileindex.IndexedViewReference
import com.daveme.chocolateCakePHP.viewfileindex.ViewFileIndexService
import com.daveme.chocolateCakePHP.viewfileindex.ViewReference
import com.daveme.chocolateCakePHP.viewfileindex.ViewReferenceData
import com.daveme.chocolateCakePHP.viewfileindex.ViewReferenceKind
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.search.FilenameIndex
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.AssignmentExpression
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.MethodReference

/**
 * The framework's rule for whether a view name reaches a view file, remembering what it finds.
 */
class ViewReferenceMatcher(private val settings: Settings) {
    private val projectDir = settings.project.guessProjectDir()
    private val fileIndex = ProjectFileIndex.getInstance(settings.project)
    private val existing = HashMap<ViewFile, Boolean>()

    /**
     * The plugin [file] belongs to, by [conventions].
     */
    fun pluginOf(conventions: ViewConventions, file: VirtualFile): String? =
        conventions.pluginOf(file, projectDir, settings)

    /**
     * Whether [file] belongs to the project rather than to one of its libraries: it is in project
     * content, or under a configured plugin's path.
     */
    fun isProjectFile(file: VirtualFile): Boolean =
        fileIndex.isInContent(file) || isInConfiguredPlugin(file, settings)

    /**
     * Whether a name resolving in [referencePlugin], or in the app when null, finds [viewFile]:
     * a name resolving in a plugin finds the plugin's file first, and the app's otherwise.
     */
    fun resolvesTo(referencePlugin: String?, viewFile: ViewFile): Boolean =
        when {
            viewFile.plugin != null -> referencePlugin == viewFile.plugin
            referencePlugin == null -> true
            else -> !exists(viewFile.copy(plugin = referencePlugin))
        }

    /**
     * Whether [reference] reaches [viewFile], taken as one hop: an unprefixed name resolves in the
     * plugin of the file it is in, except that a `cell()` name resolves in the app. A view file's
     * relative `render()` is for [relativelyReaches] to decide.
     */
    fun directlyReaches(reference: ViewReference, viewFile: ViewFile): Boolean {
        val plugin = reference.pluginPrefix
            ?: if (reference.isCellRender) null else pluginOf(viewFile.conventions, reference.file)
        return resolvesTo(plugin, viewFile)
    }

    /**
     * Whether a controller or cell rendering [callingFile] puts its relative `render()` [call] at
     * [viewFile], or the calling file's own directory does when nothing is known to render it. With
     * [acceptsUnreadablePaths], one whose template path can't be read does so for a call beside the
     * template.
     */
    fun relativelyReaches(
        callingFile: VirtualFile,
        call: ViewReferenceData,
        viewFile: ViewFile,
        acceptsUnreadablePaths: Boolean,
    ): Boolean {
        val calling = viewFileOf(settings, callingFile) ?: return false
        val render = relativeRenderOf(settings, callingFile, call.relativeName, calling, viewFile)
            ?: return false
        val renderers = RenderingControllers.renderers(settings.project, calling)
        if (renderers.isEmpty()) {
            return resolvesTo(call.pluginPrefix ?: calling.plugin, viewFile) &&
                ownDirectoryContext(settings, calling, callingFile)
                    ?.let { render.reachesIn(it, settings) } == true
        }
        return renderers.any { renderer ->
            resolvesTo(call.pluginPrefix ?: renderer.plugin, viewFile) &&
                (renderer.context(calling.conventions)?.let { render.reachesIn(it, settings) }
                    ?: (acceptsUnreadablePaths && render.isBesideTemplate))
        }
    }

    private fun exists(viewFile: ViewFile): Boolean = existing.getOrPut(viewFile) {
        val name = viewFile.templateKey.substringAfterLast('/')
        val extensions = listOf(settings.cakeTwoTemplateExtension, settings.cakeTemplateExtension, "php").distinct()
        val projectScope = GlobalSearchScope.projectScope(settings.project)
        extensions.any { extension ->
            FilenameIndex.getVirtualFilesByName("$name.$extension", projectScope).any {
                viewFileOf(settings, it) == viewFile
            }
        }
    }
}

/**
 * A relative `render()` in a view file, and the template [templateKey] it may reach. Whether it does
 * depends on the controller or cell rendering the calling file.
 */
data class RelativeRender(
    /**
     * The data view subdirectory the calling file is in, or null when it is in none.
     */
    val dataViewDirectory: String?,
    val name: String,
    val templateKey: String,
    /**
     * Whether the calling file is in the directory that the template path has to be for the call to
     * reach the template.
     */
    val isBesideTemplate: Boolean,
) {
    /**
     * Whether the call reaches the template when the calling file renders in [context].
     */
    fun reachesIn(context: TemplateContext, settings: Settings): Boolean =
        relativePathOf(name, context, dataViewDirectory, settings) == templateKey
}

/**
 * The relative `render()` of [relativeName] in [calling], the view file [callingFile], or null when
 * there is no such name.
 */
fun relativeRenderOf(
    settings: Settings,
    callingFile: VirtualFile,
    relativeName: String?,
    calling: ViewFile,
    viewFile: ViewFile,
): RelativeRender? {
    val name = relativeName ?: return null
    return RelativeRender(
        dataViewDirectoryOf(callingFile, settings),
        name,
        viewFile.templateKey,
        isBeside(settings, callingFile, calling, name, viewFile),
    )
}

// A name that goes through a parent directory needs no one directory:
private fun isBeside(
    settings: Settings,
    callingFile: VirtualFile,
    calling: ViewFile,
    name: String,
    viewFile: ViewFile,
): Boolean {
    if (".." in calling.conventions.resolveName(name, settings).name.split('/')) {
        return false
    }
    val context = ownDirectoryContext(settings, calling, callingFile) ?: return false
    return relativePathOf(name, context, dataViewDirectoryOf(callingFile, settings), settings) == viewFile.templateKey
}

/**
 * The context of a name in [calling], the view file [callingFile], when nothing is known to render
 * it: its own plugin and directory. An element or a layout has none, as it is in no controller's
 * directory.
 */
fun ownDirectoryContext(
    settings: Settings,
    calling: ViewFile,
    callingFile: VirtualFile,
): TemplateContext? {
    val elementPrefix = templatesDirOfViewFile(settings, callingFile)
        ?.let { "${it.conventions.elementDirectory}/" }
        ?: return null
    if (calling.conventions.isLayoutKey(calling.templateKey) || calling.templateKey.startsWith(elementPrefix)) {
        return null
    }
    return TemplateContext(calling.conventions, calling.plugin, emptyList(), calling.directory)
}

/**
 * A relative `render()` call, with its place in the order the calls are looked at.
 */
private class OrderedRender(val order: Int, val render: IndexedViewReference)

/**
 * The relative `render()` calls in view files whose name can be of [viewFile], those beside it
 * first and those that go through a parent directory last. Many files can render a common name, so
 * most of them may not reach it, and only the files of the calls [accepts] takes are opened.
 */
private fun relativeRendersTo(
    settings: Settings,
    viewFile: ViewFile,
    accepts: (VirtualFile, ViewReferenceData) -> Boolean,
): List<ViewReference> {
    val parts = viewFile.templateKey.split('/')
    return parts.indices
        .flatMap { ViewFileIndexService.relativeRenders(settings.project, parts.drop(it).joinToString("/")) }
        .filter { (_, data) ->
            data.pluginPrefix == null || viewFile.plugin == null || data.pluginPrefix == viewFile.plugin
        }
        .mapNotNull { render ->
            val name = render.data.relativeName ?: return@mapNotNull null
            val calling = viewFileOf(settings, render.file) ?: return@mapNotNull null
            val order = when {
                isBeside(settings, render.file, calling, name, viewFile) -> 0
                ".." !in name -> 1
                else -> 2
            }
            OrderedRender(order, render)
        }
        .sortedWith(compareBy({ it.order }, { it.render.file.path }, { it.render.data.offset }))
        .map { it.render }
        .filter { (file, data) -> accepts(file, data) }
        .mapNotNull { (file, data) -> ViewFileIndexService.referencingElement(settings.project, file, data) }
}

/**
 * The references the index has for [viewFile]: those to its own key, those in a controller to a
 * template it is the data view of, and the relative `render()` calls whose name can be of it and
 * which [acceptsRelative] takes, given the calling file and the call before the file is opened.
 */
fun indexedReferencesTo(
    settings: Settings,
    viewFile: ViewFile,
    acceptsRelative: (VirtualFile, ViewReferenceData) -> Boolean,
): List<ViewReference> {
    val direct = ViewFileIndexService.referencingElementsInSmartReadAction(settings.project, viewFile.templateKey)
    // Only a controller's names are found under a key without the data view directory:
    val throughDataView = viewFile.dataViewSourceKeys(settings)
        .flatMap { ViewFileIndexService.referencingElementsInSmartReadAction(settings.project, it) }
        .filter { hasDataView(settings, it, viewFile) }
    return (direct + throughDataView + relativeRendersTo(settings, viewFile, acceptsRelative))
        .distinctBy { listOf(it.path, it.offset, it.kind, it.pluginPrefix, it.relativeName) }
}

private fun hasDataView(settings: Settings, reference: ViewReference, viewFile: ViewFile): Boolean {
    val names = templateNamesOf(settings, reference) ?: return false
    val file = reference.psiElement?.containingFile ?: return false
    return ClassTemplateLookup.of(settings, file)
        ?.hasDataView(names, reference.pluginPrefix, viewFile.templateKey, viewFile.conventions) == true
}

// The template names a reference in a controller or cell class gives, or null for any other reference:
private fun templateNamesOf(settings: Settings, reference: ViewReference): MethodTemplateNames? {
    val kind = actionOwnerKindOf(settings, reference.file) ?: return null
    val element = reference.psiElement ?: return null
    return when (reference.kind) {
        ViewReferenceKind.METHOD ->
            (element as? Method)?.let { MethodTemplateNames(GivenTemplateName(it.name), emptyList()) }
        ViewReferenceKind.METHOD_REFERENCE -> (element as? MethodReference)?.let { actionNamesFromCall(it) }
        ViewReferenceKind.FIELD_ASSIGNMENT -> (element.parent as? AssignmentExpression)?.let { actionNamesFromCall(it) }
        // The reference is to the start of the call chain, which the calls of the chain share:
        ViewReferenceKind.VIEW_BUILDER, ViewReferenceKind.TEMPLATE_PATH ->
            PsiTreeUtil.getParentOfType(element, Method::class.java)
                ?.let { actionNamesFromControllerMethod(it, isActionMethod(it, kind)) }
        ViewReferenceKind.FIELD, ViewReferenceKind.CELL_RENDER -> null
    }
}

/**
 * The template paths a view can have when [reference], in a controller or cell class of [plugin] or
 * of the app when null, renders [viewFile]: those that put the name it gives at [viewFile], or all
 * of them when none does, as for a name with a leading slash.
 */
fun templatePathsOf(
    settings: Settings,
    reference: ViewReference,
    plugin: String?,
    viewFile: ViewFile,
): List<TemplatePath> {
    val element = reference.psiElement ?: return listOf(TemplatePath.Unreadable)
    val candidates = templatePathCandidatesAt(element)
    if (candidates.size == 1) {
        return candidates
    }
    val names = templateNamesOf(settings, reference)?.let { listOfNotNull(it.actionName) + it.names }.orEmpty()
    val controllerName = controllerPathFromControllerFile(reference.file)?.name
    val reaching = candidates.filterIsInstance<TemplatePath.Known>().filter { path ->
        val context = path.context(viewFile.conventions, plugin, controllerName)
        names.any { name ->
            val key = templateKeysOf(name.name, context, settings).firstOrNull()
            (key?.anchor is TemplateAnchor.UnderPath || key?.anchor is TemplateAnchor.ByRootRule) &&
                (key.key == viewFile.templateKey ||
                    settings.dataViewExtensions.any {
                        key.dataViewKey(it, viewFile.conventions) == viewFile.templateKey
                    })
        }
    }
    return reaching.ifEmpty { candidates }
}

/**
 * The references that reach [viewFile], each taken as one hop.
 */
fun directReferencesTo(settings: Settings, viewFile: ViewFile): List<ViewReference> {
    val matcher = ViewReferenceMatcher(settings)
    return indexedReferencesTo(settings, viewFile) { file, call ->
        matcher.relativelyReaches(file, call, viewFile, acceptsUnreadablePaths = false)
    }.filter { it.relativeName != null || matcher.directlyReaches(it, viewFile) }
}
