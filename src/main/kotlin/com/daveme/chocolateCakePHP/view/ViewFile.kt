package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.isInConfiguredPlugin
import com.daveme.chocolateCakePHP.cake.inflectedTemplateName
import com.daveme.chocolateCakePHP.cake.templateNamesFromExpression
import com.daveme.chocolateCakePHP.cake.templatesDirectoryOfViewFile
import com.daveme.chocolateCakePHP.view.viewfileindex.ElementType
import com.daveme.chocolateCakePHP.view.viewfileindex.PsiElementAndPath
import com.daveme.chocolateCakePHP.view.viewfileindex.ViewFileIndexService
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
     * to the template directory reaches it only through a controller or cell with the calling
     * file's directory, or when nothing is known to render the calling file.
     */
    fun directlyReaches(reference: PsiElementAndPath, viewFile: ViewFile): Boolean {
        val plugin = reference.pluginPrefix
            ?: if (reference.isCellRender) null else pluginOf(viewFile.structure, reference.file)
        return resolvesTo(plugin, viewFile) && reachesRelatively(reference, viewFile)
    }

    private fun reachesRelatively(reference: PsiElementAndPath, viewFile: ViewFile): Boolean {
        val calling = viewFileOf(project, settings, reference.file) ?: return true
        val directory = relativeRenderDirectory(reference, calling, viewFile, settings) ?: return true
        val controllers = RenderingControllers.of(project, calling)
        val phpIndex = PhpIndex.getInstance(project)
        return controllers.isEmpty() || controllers.any { fqn ->
            phpIndex.getClassesByFQN(fqn).any { RenderingControllers.rendersRelativeNamesIn(project, it, directory) }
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
 * The template directory [reference] from [calling] names [viewFile] relative to, when it is a
 * `render()` name in a view file without a leading slash, or null otherwise. The framework looks
 * such a name up in the rendering controller's template directory, which the index takes to be
 * the calling file's.
 */
fun relativeRenderDirectory(reference: PsiElementAndPath, calling: ViewFile, viewFile: ViewFile, settings: Settings): String? {
    if (reference.elementType != ElementType.METHOD_REFERENCE) {
        return null
    }
    val call = reference.psiElement as? MethodReference ?: return null
    if (!call.name.equals("render", ignoreCase = true)) {
        return null
    }
    val names = templateNamesFromExpression(call.parameters.firstOrNull())
        .map { inflectedTemplateName(calling.structure.resolveName(it, settings).first) }
    if (names.any { it.startsWith("/") && it.substring(1) == viewFile.templateKey }) {
        return null
    }
    val directory = calling.directory
    return directory.takeIf { names.any { !it.startsWith("/") && "$directory$it" == viewFile.templateKey } }
}

/**
 * The references that reach [viewFile], each taken as one hop.
 */
fun directReferencesTo(project: Project, settings: Settings, viewFile: ViewFile): List<PsiElementAndPath> {
    val resolution = ViewFileResolution(project, settings)
    return ViewFileIndexService.referencingElementsInSmartReadAction(project, viewFile.templateKey)
        .filter { resolution.directlyReaches(it, viewFile) }
}
