package com.daveme.chocolateCakePHP.viewfileindex

import com.daveme.chocolateCakePHP.cake.ControllerPath
import com.daveme.chocolateCakePHP.cake.cellNameOfPath
import com.daveme.chocolateCakePHP.cake.controllerBaseName
import com.daveme.chocolateCakePHP.core.findElementAt
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiManager
import com.intellij.psi.SmartPointerManager
import com.intellij.psi.SmartPsiElementPointer
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.indexing.FileBasedIndex
import com.intellij.util.indexing.ID
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.Field
import com.jetbrains.php.lang.psi.elements.FieldReference
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.MethodReference
import java.io.File

val VIEW_FILE_INDEX_KEY: ID<String, List<ViewReferenceData>> =
    ID.create("com.daveme.chocolateCakePHP.view.viewfileindex.ViewFileIndex.v2")

/**
 * The kind of code that names a template.
 */
enum class ViewReferenceKind {
    METHOD,
    METHOD_REFERENCE,
    FIELD_ASSIGNMENT,
    VIEW_BUILDER,
    FIELD,
    CELL_RENDER,
    TEMPLATE_PATH
}

/**
 * A place in a file that names a template, as the index stores it.
 */
data class ViewReferenceData(
    val methodName: String,
    val kind: ViewReferenceKind,
    val offset: Int,
    val pluginPrefix: String? = null,
    val containingMethod: String? = null,
    /**
     * The name as written of a view file's relative `render()`, or null for any other reference.
     */
    val relativeName: String? = null
)

/**
 * An entry of the index, with the file it is for.
 */
data class IndexedViewReference(val file: VirtualFile, val data: ViewReferenceData)

/**
 * A place in a file that names a template, with its element.
 */
data class ViewReference(
    val path: String,
    val file: VirtualFile,
    val elementPointer: SmartPsiElementPointer<PsiElement>,
    val offset: Int,
    val kind: ViewReferenceKind,
    val pluginPrefix: String? = null,
    /**
     * The name as written of a view file's relative `render()`, or null for any other reference.
     */
    val relativeName: String? = null
) {
    val nameWithoutExtension: String by lazy { File(path).nameWithoutExtension }
    val cellName: String? by lazy { cellNameOfPath(path) }
    val controllerPath: ControllerPath? by lazy { controllerPathOfPath() }
    val psiElement: PsiElement? get() = elementPointer.element
    val isCellRender: Boolean get() = kind == ViewReferenceKind.CELL_RENDER

    private fun controllerPathOfPath(): ControllerPath? {
        val parts = path.split("/")
        if (parts.size < 2) {
            return null
        }
        return if ("Controller" in parts) {
            ControllerPath(
                prefix = parts.reversed()
                    .drop(1)
                    .takeWhile { it != "Controller" }
                    .joinToString("/"),
                name = nameWithoutExtension.controllerBaseName() ?: return null,
            )
        } else {
            null
        }
    }
}

/**
 * The index key of the relative `render()` calls in view files whose name ends with [end], apart from
 * the paths under a templates directory. What the name is relative to depends on the controller
 * rendering the file.
 */
fun relativeRenderKey(end: String): String = "render:$end"

/**
 * What renders a template, read from [ViewFileIndex].
 */
object ViewFileIndexService {
    /**
     * The references to the template [templateKey]. Call it in a read action, with the indexes
     * ready.
     */
    fun referencesTo(
        project: Project,
        templateKey: String
    ): List<ViewReference> {
        val result = mutableListOf<ViewReference>()
        FileBasedIndex.getInstance().processValues(
            VIEW_FILE_INDEX_KEY,
            templateKey,
            null,
            { indexedFile, referenceDataList ->
                ProgressManager.checkCanceled()
                referenceDataList.mapNotNullTo(result) { referencingElement(project, indexedFile, it) }
                true
            },
            GlobalSearchScope.projectScope(project),
        )
        return result
    }

    /**
     * The entries of the relative `render()` calls in view files whose name ends with [end], each
     * with its file, without opening the files.
     */
    fun relativeRenders(project: Project, end: String): List<IndexedViewReference> {
        val result = mutableListOf<IndexedViewReference>()
        FileBasedIndex.getInstance().processValues(
            VIEW_FILE_INDEX_KEY,
            relativeRenderKey(end),
            null,
            { indexedFile, referenceDataList ->
                ProgressManager.checkCanceled()
                referenceDataList.mapTo(result) { IndexedViewReference(indexedFile, it) }
                true
            },
            GlobalSearchScope.projectScope(project),
        )
        return result
    }

    /**
     * The element the entry [data] of [file] refers to, or null when it is not there.
     */
    fun referencingElement(project: Project, file: VirtualFile, data: ViewReferenceData): ViewReference? {
        ProgressManager.checkCanceled()
        val leaf = PsiManager.getInstance(project).findFile(file)?.findElementAt(data.offset) ?: return null
        val element = when (data.kind) {
            ViewReferenceKind.METHOD_REFERENCE -> PsiTreeUtil.getParentOfType(leaf, MethodReference::class.java, false)
            ViewReferenceKind.METHOD -> PsiTreeUtil.getParentOfType(leaf, Method::class.java, false)
            ViewReferenceKind.FIELD_ASSIGNMENT -> PsiTreeUtil.getParentOfType(leaf, FieldReference::class.java, false)
            ViewReferenceKind.VIEW_BUILDER -> PsiTreeUtil.getParentOfType(leaf, MethodReference::class.java, false)
            ViewReferenceKind.FIELD -> PsiTreeUtil.getParentOfType(leaf, Field::class.java, false)
            ViewReferenceKind.CELL_RENDER -> PsiTreeUtil.getParentOfType(leaf, MethodReference::class.java, false)
            ViewReferenceKind.TEMPLATE_PATH ->
                PsiTreeUtil.getParentOfType(leaf, MethodReference::class.java, FieldReference::class.java)
        } ?: return null
        val pointer = SmartPointerManager.getInstance(project).createSmartPsiElementPointer<PsiElement>(element)
        return ViewReference(file.path, file, pointer, data.offset, data.kind, data.pluginPrefix, data.relativeName)
    }

    /**
     * The template keys the view file index gives the action [action] of the class [classFqn]:
     * the templates its `setTemplate()` calls name, then its default template under each
     * template path it sets, then its default template. Within each, a template under a path
     * comes ahead of one in the class's own directory. Empty when the class or the action is
     * not found.
     */
    fun actionTemplateKeys(project: Project, classFqn: String, action: String): List<String> {
        val fileIndex = FileBasedIndex.getInstance()
        val entries = PhpIndex.getInstance(project).getClassesByFQN(classFqn)
            .mapNotNull { it.containingFile?.virtualFile }
            .distinct()
            .flatMap { fileIndex.getFileData(VIEW_FILE_INDEX_KEY, it, project).entries }
        fun keysWhere(matches: (ViewReferenceData) -> Boolean): List<String> =
            entries.filter { (_, data) -> data.any(matches) }.map { it.key }
        val default = keysWhere {
            it.kind == ViewReferenceKind.METHOD && it.methodName.equals(action, ignoreCase = true)
        }
        val ownDir = default.firstOrNull()?.substringBeforeLast('/', "")?.let { "$it/" }
        // The index does not keep the order its keys were added in:
        val order = compareBy<String>({ ownDir != null && it.startsWith(ownDir) }, { it })
        fun keysOfAction(kind: ViewReferenceKind): List<String> = keysWhere {
            it.kind == kind && it.containingMethod.equals(action, ignoreCase = true)
        }.sortedWith(order)
        val named = keysOfAction(ViewReferenceKind.VIEW_BUILDER)
        val defaultUnderPath = keysOfAction(ViewReferenceKind.TEMPLATE_PATH)
        return (named + defaultUnderPath + default.sortedWith(order)).distinct()
    }
}
