package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.isInConfiguredPlugin
import com.daveme.chocolateCakePHP.cake.inflectedTemplateName
import com.daveme.chocolateCakePHP.cake.templateNamesFromExpression
import com.daveme.chocolateCakePHP.cake.templatesDirectoryOfViewFile
import com.daveme.chocolateCakePHP.view.viewfileindex.ElementType
import com.daveme.chocolateCakePHP.view.viewfileindex.PsiElementAndPath
import com.daveme.chocolateCakePHP.view.viewfileindex.ViewFileIndexService
import com.daveme.chocolateCakePHP.resolveViewPath
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.search.FilenameIndex
import com.intellij.psi.search.GlobalSearchScope
import com.jetbrains.php.PhpIndex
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
     * plugin of the file it is in, except that a `cell()` name resolves in the app. A name relative
     * to the template directory reaches it only through a controller or cell that puts the name
     * there, or when nothing is known to render the calling file.
     */
    fun directlyReaches(reference: PsiElementAndPath, viewFile: ViewFile): Boolean {
        val plugin = reference.pluginPrefix
            ?: if (reference.isCellRender) null else pluginOf(viewFile.structure, reference.file)
        return resolvesTo(plugin, viewFile) && reachesRelatively(reference, viewFile)
    }

    private fun reachesRelatively(reference: PsiElementAndPath, viewFile: ViewFile): Boolean {
        val calling = viewFileOf(project, settings, reference.file) ?: return true
        val render = relativeRenderOf(reference, calling, viewFile, settings) ?: return true
        val renderers = RenderingControllers.renderers(project, calling)
        val phpIndex = PhpIndex.getInstance(project)
        return renderers.isEmpty() || renderers.any { renderer ->
            phpIndex.getClassesByFQN(renderer.fqn).any { phpClass ->
                phpClass.containingFile?.virtualFile?.let { pluginOf(calling.structure, it) } == renderer.plugin &&
                    RenderingControllers.reachesByRelativeRender(project, phpClass, renderer.plugin, render)
            }
        }
    }

    private fun exists(viewFile: ViewFile): Boolean = existing.getOrPut(viewFile) {
        val name = viewFile.templateKey.substringAfterLast('/')
        val extensions = listOf(settings.cake2TemplateExtension, settings.cakeTemplateExtension, "php").distinct()
        extensions.any { extension ->
            FilenameIndex.getVirtualFilesByName("$name.$extension", GlobalSearchScope.projectScope(project)).any {
                viewFileOf(project, settings, it) == viewFile
            }
        }
    }
}

/**
 * A relative `render()` in a view file that the index links to the template [templateKey]. Which
 * template it reaches depends on the controller or cell rendering the calling file.
 */
data class RelativeRender(
    val calling: ViewFile,
    val callingFile: VirtualFile,
    val names: Set<String>,
    val templateKey: String,
) {
    /**
     * Whether the call reaches the template when the calling file renders in [context].
     */
    fun reachesIn(context: TemplateContext, settings: Settings): Boolean =
        context.defaultPath == calling.directory &&
            names.any { relativePathOf(it, context, calling, callingFile, settings) == templateKey }
}

/**
 * The relative `render()` that [reference] from [calling] is, when it names [viewFile] without a
 * leading slash, or null otherwise. The index takes such a name to be under the calling file's
 * directory.
 */
fun relativeRenderOf(reference: PsiElementAndPath, calling: ViewFile, viewFile: ViewFile, settings: Settings): RelativeRender? {
    if (reference.elementType != ElementType.METHOD_REFERENCE) {
        return null
    }
    val call = reference.psiElement as? MethodReference ?: return null
    if (!call.name.equals("render", ignoreCase = true)) {
        return null
    }
    val paths = templateNamesFromExpression(call.parameters.firstOrNull())
        .map { it to calling.structure.resolveName(it, settings) }
        .filter { (_, resolved) -> resolved.second == reference.pluginPrefix }
        .map { (name, resolved) ->
            name to (calling.structure.dotRootedPath(resolved.first)?.let { "/$it" } ?: inflectedTemplateName(resolved.first))
        }
    if (paths.any { (_, path) -> path.startsWith("/") && resolveViewPath(path.substring(1)) == viewFile.templateKey }) {
        return null
    }
    val names = paths.filter { (_, path) -> !path.startsWith("/") && "/${viewFile.templateKey}".endsWith("/${endOf(path)}") }
        .mapTo(linkedSetOf()) { it.first }
    return if (names.isEmpty()) null else RelativeRender(calling, reference.file, names, viewFile.templateKey)
}

// The part of a template name after its last `..`, which the key of its template always ends with:
private fun endOf(path: String): String =
    path.split('/').takeLastWhile { it != ".." }.filter { it.isNotEmpty() && it != "." }.joinToString("/")

/**
 * The references that reach [viewFile], each taken as one hop.
 */
fun directReferencesTo(project: Project, settings: Settings, viewFile: ViewFile): List<PsiElementAndPath> {
    val resolution = ViewFileResolution(project, settings)
    return ViewFileIndexService.referencingElementsInSmartReadAction(project, viewFile.templateKey)
        .filter { resolution.directlyReaches(it, viewFile) }
}
