package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.core.CakePhpFilesModificationTracker
import com.daveme.chocolateCakePHP.core.Settings
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.roots.ProjectRootManager
import com.intellij.openapi.util.Key
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.psi.PsiFile
import com.intellij.psi.util.CachedValue
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager

/**
 * A view file, by its conventions: its template key, and the plugin it belongs to, or null for
 * the app.
 */
data class ViewFile(val conventions: ViewConventions, val templateKey: String, val plugin: String?) {

    /**
     * The directory of this view file's template key, with a trailing slash, or empty at the root.
     */
    val directory: String get() = templateKey.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }

    /**
     * This view file as text for a type signature, its parts separated by [separator].
     */
    fun encode(separator: Char): String =
        "${conventions.id}$templateKey$separator${plugin.orEmpty()}"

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
            val conventions = text.firstOrNull()?.let { ViewConventions.ofId(it) } ?: return null
            val templateKey = text.substring(1).substringBefore(separator)
            if (templateKey.isEmpty()) {
                return null
            }
            val plugin = text.substringAfter(separator, "").ifEmpty { null }
            return ViewFile(conventions, templateKey, plugin)
        }
    }
}

/**
 * [file] as a view file, when it is one. A file in the app's override directory for a
 * plugin belongs to that plugin, under the key it has in the plugin.
 */
fun viewFileOf(project: Project, settings: Settings, file: VirtualFile): ViewFile? {
    val templatesDir = templatesDirectoryOfViewFile(project, settings, file) ?: return null
    val conventions = templatesDir.conventions
    val relativePath = VfsUtil.getRelativePath(file, templatesDir.directory) ?: return null
    val key = templateKeyOfPath(templatesDir, settings, relativePath)
    val plugin = conventions.pluginOf(file, project.guessProjectDir(), settings)
        ?: return ViewFile(conventions, key, null)
    return ViewFile(conventions, key.removePrefix(conventions.overridePrefix(plugin)), plugin)
}

private val VIEW_FILE_KEY = Key.create<CachedValue<ViewFile?>>("com.daveme.chocolateCakePHP.cake.ViewFile")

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
 * Whether [file] is in the element directory of its templates directory.
 */
internal fun isElementFile(file: PsiFile, settings: Settings): Boolean {
    val project = file.project
    val templatesDir = templatesDirectoryOfViewFile(project, settings, file)
        ?: return false

    val virtualFile = file.virtualFile ?: return false
    val viewFile = viewFileOf(project, settings, virtualFile)
        ?: return false

    return viewFile.templateKey.startsWith("${templatesDir.conventions.elementDirectory}/")
}
