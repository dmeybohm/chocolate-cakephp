package com.daveme.chocolateCakePHP.view.template

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.GivenTemplateName
import com.daveme.chocolateCakePHP.cake.MethodTemplateNames
import com.daveme.chocolateCakePHP.cake.TemplateContext
import com.daveme.chocolateCakePHP.cake.TemplateDirStructure
import com.daveme.chocolateCakePHP.cake.TemplatePath
import com.daveme.chocolateCakePHP.cake.actionNamesFromControllerMethod
import com.daveme.chocolateCakePHP.cake.actionNamesFromRenderCall
import com.daveme.chocolateCakePHP.cake.actionNamesFromViewAssignment
import com.daveme.chocolateCakePHP.cake.actionOwnerKindOf
import com.daveme.chocolateCakePHP.cake.controllerPathFromControllerFile
import com.daveme.chocolateCakePHP.cake.isActionMethod
import com.daveme.chocolateCakePHP.cake.isInConfiguredPlugin
import com.daveme.chocolateCakePHP.cake.templatePathCandidatesAt
import com.daveme.chocolateCakePHP.cake.templatesDirectoryOfViewFile
import com.daveme.chocolateCakePHP.index.CakePhpFilesModificationTracker
import com.daveme.chocolateCakePHP.view.template.index.ElementType
import com.daveme.chocolateCakePHP.view.template.index.PsiElementAndPath
import com.daveme.chocolateCakePHP.view.template.index.ViewFileIndexService
import com.daveme.chocolateCakePHP.view.template.index.ViewReferenceData
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.openapi.roots.ProjectRootManager
import com.intellij.openapi.util.Key
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.psi.PsiFile
import com.intellij.psi.search.FilenameIndex
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.util.CachedValue
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.AssignmentExpression
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.MethodReference

/**
 * A view file, by the conventions of its structure: its template key, and the plugin it belongs
 * to, or null for the app.
 */
data class ViewFile(val structure: TemplateDirStructure, val templateKey: String, val plugin: String?) {

    /**
     * The directory of this view file's template key, with a trailing slash, or empty at the root.
     */
    val directory: String get() = templateKey.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }

    /**
     * This view file as text for a type signature, its parts separated by [separator].
     */
    fun encode(separator: Char): String =
        "${structure.id}$templateKey$separator${plugin.orEmpty()}"

    /**
     * The keys this view file's template has when the view file is a data view: its own key without
     * each directory named for a data view extension, one at a time.
     */
    fun dataViewSourceKeys(settings: Settings): List<String> {
        val parts = templateKey.split('/')
        return parts.dropLast(1).indices
            .filter { parts[it] in settings.dataViewExtensions }
            .map { index -> parts.filterIndexed { i, _ -> i != index }.joinToString("/") }
            .distinct()
    }

    companion object {
        /**
         * The view file [encode] gave [text].
         */
        fun decode(text: String, separator: Char): ViewFile? {
            val structure = text.firstOrNull()?.let { TemplateDirStructure.ofId(it) } ?: return null
            val templateKey = text.substring(1).substringBefore(separator)
            if (templateKey.isEmpty()) {
                return null
            }
            val plugin = text.substringAfter(separator, "").ifEmpty { null }
            return ViewFile(structure, templateKey, plugin)
        }
    }
}

/**
 * [file] as a view file, when it is one. A file in the app's override directory for a
 * plugin belongs to that plugin, under the key it has in the plugin.
 */
fun viewFileOf(project: Project, settings: Settings, file: VirtualFile): ViewFile? {
    val templatesDir = templatesDirectoryOfViewFile(project, settings, file) ?: return null
    val structure = TemplateDirStructure.of(templatesDir)
    val relativePath = VfsUtil.getRelativePath(file, templatesDir.directory) ?: return null
    val key = ViewFileIndexService.canonicalizeFilenameToKey(templatesDir, settings, relativePath)
    val plugin = structure.pluginOf(file, project.guessProjectDir(), settings)
        ?: return ViewFile(structure, key, null)
    return ViewFile(structure, key.removePrefix(structure.overridePrefix(plugin)), plugin)
}

private val VIEW_FILE_KEY = Key.create<CachedValue<ViewFile?>>("com.daveme.chocolateCakePHP.view.ViewFile")

/**
 * [file] as a view file, when it is one, kept until a file is moved or renamed, or the roots or
 * the settings change.
 */
fun viewFileOf(project: Project, settings: Settings, file: PsiFile): ViewFile? {
    val original = file.originalFile
    val virtualFile = original.virtualFile ?: return null
    return CachedValuesManager.getManager(project).getCachedValue(
        original,
        VIEW_FILE_KEY,
        {
            CachedValueProvider.Result.create(
                viewFileOf(project, settings, virtualFile),
                VirtualFileManager.VFS_STRUCTURE_MODIFICATIONS,
                ProjectRootManager.getInstance(project),
                settings.modificationTracker,
                project.getService(CakePhpFilesModificationTracker::class.java),
            )
        },
        false
    )
}

/**
 * The framework's rule for whether a view name reaches a view file, remembering what it finds.
 */
class ViewFileResolution(private val project: Project, private val settings: Settings) {
    private val projectDir = project.guessProjectDir()
    private val fileIndex = ProjectFileIndex.getInstance(project)
    private val existing = HashMap<ViewFile, Boolean>()

    /**
     * The plugin [file] belongs to, by the conventions of [structure].
     */
    fun pluginOf(structure: TemplateDirStructure, file: VirtualFile): String? =
        structure.pluginOf(file, projectDir, settings)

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
    fun directlyReaches(reference: PsiElementAndPath, viewFile: ViewFile): Boolean {
        val plugin = reference.pluginPrefix
            ?: if (reference.isCellRender) null else pluginOf(viewFile.structure, reference.file)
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
        val calling = viewFileOf(project, settings, callingFile) ?: return false
        val render = relativeRenderOf(project, settings, callingFile, call.relativeName, calling, viewFile) ?: return false
        val renderers = RenderingControllers.renderers(project, calling)
        if (renderers.isEmpty()) {
            return resolvesTo(call.pluginPrefix ?: calling.plugin, viewFile) &&
                ownDirectoryContext(project, settings, calling, callingFile)?.let { render.reachesIn(it, settings) } == true
        }
        return renderers.any { renderer ->
            resolvesTo(call.pluginPrefix ?: renderer.plugin, viewFile) &&
                (renderer.context(calling.structure)?.let { render.reachesIn(it, settings) }
                    ?: (acceptsUnreadablePaths && render.isBesideTemplate))
        }
    }

    private fun exists(viewFile: ViewFile): Boolean = existing.getOrPut(viewFile) {
        val name = viewFile.templateKey.substringAfterLast('/')
        val extensions = listOf(settings.cakeTwoTemplateExtension, settings.cakeTemplateExtension, "php").distinct()
        extensions.any { extension ->
            FilenameIndex.getVirtualFilesByName("$name.$extension", GlobalSearchScope.projectScope(project)).any {
                viewFileOf(project, settings, it) == viewFile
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
    project: Project,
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
        isBeside(project, settings, callingFile, calling, name, viewFile),
    )
}

// A name that goes through a parent directory needs no one directory:
private fun isBeside(
    project: Project,
    settings: Settings,
    callingFile: VirtualFile,
    calling: ViewFile,
    name: String,
    viewFile: ViewFile,
): Boolean {
    if (".." in calling.structure.resolveName(name, settings).first.split('/')) {
        return false
    }
    val context = ownDirectoryContext(project, settings, calling, callingFile) ?: return false
    return relativePathOf(name, context, dataViewDirectoryOf(callingFile, settings), settings) == viewFile.templateKey
}

/**
 * The context of a name in [calling], the view file [callingFile], when nothing is known to render
 * it: its own plugin and directory. An element or a layout has none, as it is in no controller's
 * directory.
 */
fun ownDirectoryContext(project: Project, settings: Settings, calling: ViewFile, callingFile: VirtualFile): TemplateContext? {
    val elementPrefix = templatesDirectoryOfViewFile(project, settings, callingFile)?.let { "${it.elementDirName}/" } ?: return null
    if (calling.structure.isLayoutKey(calling.templateKey) || calling.templateKey.startsWith(elementPrefix)) {
        return null
    }
    return TemplateContext(calling.structure, calling.plugin, emptyList(), calling.directory)
}

/**
 * The part of a relative template name after its last `..`, which the key of its template always
 * ends with.
 */
fun endOfRelativeName(path: String): String =
    path.split('/').takeLastWhile { it != ".." }.filter { it.isNotEmpty() && it != "." }.joinToString("/")

/**
 * The relative `render()` calls in view files whose name can be of [viewFile], those beside it
 * first and those that go through a parent directory last. Many files can render a common name, so
 * most of them may not reach it, and only the files of the calls [accepts] takes are opened.
 */
private fun relativeRendersTo(
    project: Project,
    settings: Settings,
    viewFile: ViewFile,
    accepts: (VirtualFile, ViewReferenceData) -> Boolean,
): List<PsiElementAndPath> {
    val parts = viewFile.templateKey.split('/')
    return parts.indices
        .flatMap { ViewFileIndexService.relativeRenders(project, parts.drop(it).joinToString("/")) }
        .filter { (_, data) -> data.pluginPrefix == null || viewFile.plugin == null || data.pluginPrefix == viewFile.plugin }
        .mapNotNull { (file, data) ->
            val name = data.relativeName ?: return@mapNotNull null
            val calling = viewFileOf(project, settings, file) ?: return@mapNotNull null
            val order = when {
                isBeside(project, settings, file, calling, name, viewFile) -> 0
                ".." !in name -> 1
                else -> 2
            }
            Triple(order, file, data)
        }
        .sortedWith(compareBy({ it.first }, { it.second.path }, { it.third.offset }))
        .filter { (_, file, data) -> accepts(file, data) }
        .mapNotNull { (_, file, data) -> ViewFileIndexService.referencingElement(project, file, data) }
}

/**
 * The references the index has for [viewFile]: those to its own key, those in a controller to a
 * template it is the data view of, and the relative `render()` calls whose name can be of it and
 * which [acceptsRelative] takes, given the calling file and the call before the file is opened.
 */
fun indexedReferencesTo(
    project: Project,
    settings: Settings,
    viewFile: ViewFile,
    acceptsRelative: (VirtualFile, ViewReferenceData) -> Boolean,
): List<PsiElementAndPath> {
    val direct = ViewFileIndexService.referencingElementsInSmartReadAction(project, viewFile.templateKey)
    // Only a controller's names are found under a key without the data view directory:
    val throughDataView = viewFile.dataViewSourceKeys(settings)
        .flatMap { ViewFileIndexService.referencingElementsInSmartReadAction(project, it) }
        .filter { hasDataView(project, settings, it, viewFile) }
    return (direct + throughDataView + relativeRendersTo(project, settings, viewFile, acceptsRelative))
        .distinctBy { listOf(it.path, it.offset, it.elementType, it.pluginPrefix, it.relativeName) }
}

private fun hasDataView(project: Project, settings: Settings, reference: PsiElementAndPath, viewFile: ViewFile): Boolean {
    val names = templateNamesOf(settings, reference) ?: return false
    val file = reference.psiElement?.containingFile ?: return false
    return ClassTemplateLookup.of(project, settings, file)
        ?.hasDataView(names, reference.pluginPrefix, viewFile.templateKey, viewFile.structure) == true
}

// The template names a reference in a controller or cell class gives, or null for any other reference:
private fun templateNamesOf(settings: Settings, reference: PsiElementAndPath): MethodTemplateNames? {
    val kind = actionOwnerKindOf(settings, reference.file) ?: return null
    val element = reference.psiElement ?: return null
    return when (reference.elementType) {
        ElementType.METHOD -> (element as? Method)?.let { MethodTemplateNames(GivenTemplateName(it.name), emptyList()) }
        ElementType.METHOD_REFERENCE -> (element as? MethodReference)?.let { actionNamesFromRenderCall(it) }
        ElementType.FIELD_ASSIGNMENT -> (element.parent as? AssignmentExpression)?.let { actionNamesFromViewAssignment(it) }
        // The reference is to the start of the call chain, which the calls of the chain share:
        ElementType.VIEW_BUILDER, ElementType.TEMPLATE_PATH -> PsiTreeUtil.getParentOfType(element, Method::class.java)
            ?.let { actionNamesFromControllerMethod(it, isActionMethod(it, kind)) }
        ElementType.FIELD, ElementType.CELL_RENDER -> null
    }
}

/**
 * The template paths a view can have when [reference], in a controller or cell class of [plugin] or
 * of the app when null, renders [viewFile]: those that put the name it gives at [viewFile], or all
 * of them when none does, as for a name with a leading slash.
 */
fun templatePathsOf(settings: Settings, reference: PsiElementAndPath, plugin: String?, viewFile: ViewFile): List<TemplatePath> {
    val element = reference.psiElement ?: return listOf(TemplatePath.Unreadable)
    val candidates = templatePathCandidatesAt(element)
    if (candidates.size == 1) {
        return candidates
    }
    val names = templateNamesOf(settings, reference)?.let { listOfNotNull(it.actionName) + it.names }.orEmpty()
    val controllerName = controllerPathFromControllerFile(reference.file)?.name
    val reaching = candidates.filterIsInstance<TemplatePath.Known>().filter { path ->
        val context = path.context(viewFile.structure, plugin, controllerName)
        names.any { name ->
            val key = templateKeysOf(name.name, context, settings).firstOrNull()
            (key?.anchor is TemplateAnchor.UnderPath || key?.anchor is TemplateAnchor.ByRootRule) &&
                (key.key == viewFile.templateKey ||
                    settings.dataViewExtensions.any { key.dataViewKey(it, viewFile.structure) == viewFile.templateKey })
        }
    }
    return reaching.ifEmpty { candidates }
}

/**
 * The references that reach [viewFile], each taken as one hop.
 */
fun directReferencesTo(project: Project, settings: Settings, viewFile: ViewFile): List<PsiElementAndPath> {
    val resolution = ViewFileResolution(project, settings)
    return indexedReferencesTo(project, settings, viewFile) { file, call ->
        resolution.relativelyReaches(file, call, viewFile, acceptsUnreadablePaths = false)
    }.filter { it.relativeName != null || resolution.directlyReaches(it, viewFile) }
}
