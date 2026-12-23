package com.daveme.chocolateCakePHP.view.viewfileindex

import com.daveme.chocolateCakePHP.*
import com.daveme.chocolateCakePHP.cake.*
import com.daveme.chocolateCakePHP.php.findElementAt
import com.daveme.chocolateCakePHP.php.removeFromEnd
import com.daveme.chocolateCakePHP.php.removeFromStart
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

val VIEW_FILE_INDEX_KEY : ID<String, List<ViewReferenceData>> =
    ID.create("com.daveme.chocolateCakePHP.view.viewfileindex.ViewFileIndex.v2")

enum class ElementType {
    METHOD,
    METHOD_REFERENCE,
    FIELD_ASSIGNMENT,
    VIEW_BUILDER,
    FIELD,
    CELL_RENDER,
    TEMPLATE_PATH
}

data class ViewReferenceData(
    val methodName: String,
    val elementType: ElementType,
    val offset: Int,
    val pluginPrefix: String? = null,
    val containingMethod: String? = null,
    val relativeName: String? = null    // The name as written, of a view file's relative render()
)

data class PsiElementAndPath(
    val path: String,
    val file: VirtualFile,
    val elementPointer: SmartPsiElementPointer<PsiElement>,
    val offset: Int,
    val elementType: ElementType,
    val pluginPrefix: String? = null,
    /**
     * The name as written of a view file's relative `render()`, or null for any other reference.
     */
    val relativeName: String? = null
) {
    val nameWithoutExtension: String by lazy { File(path).nameWithoutExtension }
    val cellName: String? by lazy { cellNameFromPath(path) }
    val controllerPath: ControllerPath? by lazy {  controllerPathFromPsiElementAndPath() }
    val psiElement: PsiElement? get() = elementPointer.element
    val isCellRender: Boolean get() = elementType == ElementType.CELL_RENDER

    private fun controllerPathFromPsiElementAndPath(): ControllerPath? {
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
                name = nameWithoutExtension.controllerBaseName() ?: return null
            )
        } else {
            null
        }
    }
}


data class ViewPathPrefix(
    val prefix: String
)

data class RenderPath(
    val path: String,
) {
    val isAbsolute: Boolean get() = path.startsWith("/")
}

data class ControllerInfo(
    val virtualFile: VirtualFile,
    val isCakeTwo: Boolean
)

fun lookupControllerFileInfo(controllerFile: VirtualFile, settings: Settings): ControllerInfo {
    return ControllerInfo(
        controllerFile,
        isCakeTwoController(controllerFile, settings)
    )
}

/**
 * Check if a directory matches a potentially nested cakeTwoAppDirectory path.
 * For "src/app", verifies the directory is "app" and its parent is "src".
 */
private fun matchesCakeTwoAppDirectory(directory: VirtualFile, settings: Settings): Boolean {
    val appDirPath = settings.cakeTwoAppDirectory
    if (!appDirPath.contains("/")) {
        return directory.name == appDirPath
    }
    val pathParts = appDirPath.split("/").reversed()
    var current: VirtualFile? = directory
    for (part in pathParts) {
        if (current == null || current.name != part) {
            return false
        }
        current = current.parent
    }
    return true
}

private fun isCakeTwoController(
    controllerFile: VirtualFile,
    settings: Settings
): Boolean {
    var controllerDir: VirtualFile? = controllerFile.parent
    while (controllerDir != null && controllerDir.name != "Controller") {
        controllerDir = controllerDir.parent
    }
    if (controllerDir == null) {
        return false
    }
    val topSourceDir = controllerDir.parent ?: return false
    if (isCakeTwoPluginDirectory(topSourceDir, settings)) {
        return true
    }
    if (!matchesCakeTwoAppDirectory(topSourceDir, settings)) {
        return false
    }
    // Both settings match by trailing components, so when one nests the other the longer one names the directory:
    return !matchesAppDirectory(topSourceDir, settings) ||
        pathComponentCount(settings.cakeTwoAppDirectory) > pathComponentCount(settings.appDirectory)
}

private fun pathComponentCount(path: String): Int = path.split("/").size

// CakePHP 3+ plugins have `src` between the plugin and its `Controller` directory, so they don't match:
private fun isCakeTwoPluginDirectory(directory: VirtualFile, settings: Settings): Boolean {
    val pluginsDir = directory.parent
    if (pluginsDir != null && pluginsDir.name in cakeTwoPluginDirectoryNames &&
        pluginsDir.parent?.let { matchesCakeTwoAppDirectory(it, settings) } == true) {
        return true
    }
    return configuredCakeTwoPluginOfDirectory(directory, settings) != null
}

/**
 * The index key of the relative `render()` calls in view files whose name ends with [end], apart from
 * the paths under a templates directory. What the name is relative to depends on the controller
 * rendering the file.
 */
fun relativeRenderKey(end: String): String = "render:$end"

object ViewFileIndexService {
    fun canonicalizeFilenameToKey(
        templatesDirectory: TemplatesDir,
        settings: Settings,
        filename: String
    ): String {
        val extension = when (templatesDirectory) {
            is CakeTwoTemplatesDir -> ".${settings.cakeTwoTemplateExtension}"
            is CakeThreeTemplatesDir -> ".${settings.cakeTemplateExtension}"
            is CakeFourAndLaterTemplatesDir -> ".php"
        }
        var result = filename
            .removeFromStart(templatesDirectory.directory.path)
            .removeFromStart("/")
            .removeFromEnd(extension, ignoreCase = true)
        for (dataViewExtension in settings.dataViewExtensions) {
            val next = result.removeImmediateParentDir(dataViewExtension)
            if (next != result) {
                result = next
                break
            }
        }
        return result
    }

    // Assumes: read lock held + smart mode (indices ready)
    fun referencingElementsInSmartReadAction(
        project: Project,
        filenameKey: String
    ): List<PsiElementAndPath> {
        val result = mutableListOf<PsiElementAndPath>()
        FileBasedIndex.getInstance().processValues(VIEW_FILE_INDEX_KEY, filenameKey, null,
            { indexedFile, referenceDataList ->
                ProgressManager.checkCanceled()
                referenceDataList.mapNotNullTo(result) { referencingElement(project, indexedFile, it) }
                true
            },
            GlobalSearchScope.projectScope(project)
        )
        return result
    }

    /**
     * The entries of the relative `render()` calls in view files whose name ends with [end], each
     * with its file, without opening the files.
     */
    fun relativeRenders(project: Project, end: String): List<Pair<VirtualFile, ViewReferenceData>> {
        val result = mutableListOf<Pair<VirtualFile, ViewReferenceData>>()
        FileBasedIndex.getInstance().processValues(VIEW_FILE_INDEX_KEY, relativeRenderKey(end), null,
            { indexedFile, referenceDataList ->
                ProgressManager.checkCanceled()
                referenceDataList.mapTo(result) { indexedFile to it }
                true
            },
            GlobalSearchScope.projectScope(project)
        )
        return result
    }

    /**
     * The element the entry [data] of [file] refers to, or null when it is not there.
     */
    fun referencingElement(project: Project, file: VirtualFile, data: ViewReferenceData): PsiElementAndPath? {
        ProgressManager.checkCanceled()
        val leaf = PsiManager.getInstance(project).findFile(file)?.findElementAt(data.offset) ?: return null
        val element = when (data.elementType) {
            ElementType.METHOD_REFERENCE -> PsiTreeUtil.getParentOfType(leaf, MethodReference::class.java, false)
            ElementType.METHOD -> PsiTreeUtil.getParentOfType(leaf, Method::class.java, false)
            ElementType.FIELD_ASSIGNMENT -> PsiTreeUtil.getParentOfType(leaf, FieldReference::class.java, false)
            ElementType.VIEW_BUILDER -> PsiTreeUtil.getParentOfType(leaf, MethodReference::class.java, false)
            ElementType.FIELD -> PsiTreeUtil.getParentOfType(leaf, Field::class.java, false)
            ElementType.CELL_RENDER -> PsiTreeUtil.getParentOfType(leaf, MethodReference::class.java, false)
            ElementType.TEMPLATE_PATH ->
                PsiTreeUtil.getParentOfType(leaf, MethodReference::class.java, FieldReference::class.java)
        } ?: return null
        val pointer = SmartPointerManager.getInstance(project).createSmartPsiElementPointer<PsiElement>(element)
        return PsiElementAndPath(file.path, file, pointer, data.offset, data.elementType, data.pluginPrefix, data.relativeName)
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
        val default = keysWhere { it.elementType == ElementType.METHOD && it.methodName.equals(action, ignoreCase = true) }
        val ownDirectory = default.firstOrNull()?.substringBeforeLast('/', "")?.let { "$it/" }
        // The index does not keep the order its keys were added in:
        val order = compareBy<String>({ ownDirectory != null && it.startsWith(ownDirectory) }, { it })
        fun keysOfAction(elementType: ElementType): List<String> = keysWhere {
            it.elementType == elementType && it.containingMethod.equals(action, ignoreCase = true)
        }.sortedWith(order)
        val named = keysOfAction(ElementType.VIEW_BUILDER)
        val defaultUnderPath = keysOfAction(ElementType.TEMPLATE_PATH)
        return (named + defaultUnderPath + default.sortedWith(order)).distinct()
    }

}

private fun isTemplateDir(currentDir: VirtualFile): Boolean {
    return currentDir.name == "templates" ||
            currentDir.name == "Template" ||
            currentDir.name == "View"
}

fun viewPathPrefixFromSourceFile(
    projectDir: VirtualFile,
    sourceFile: VirtualFile,
): ViewPathPrefix? {
    // For render() calls inside a controller, we want to append the implicit
    // controller path if the path is not absolute, and otherwise use the render
    // path directly if it is.
    val controllerPath = controllerPathFromControllerFile(sourceFile)
    if (controllerPath != null) {
        return ViewPathPrefix(controllerPath.viewPath)
    }
    val cellPath = cellPathFromCellFile(projectDir, sourceFile)
    if (cellPath != null) {
        return ViewPathPrefix(cellPath.viewPath)
    }

    val containingDir = sourceFile.parent ?: return null
    return viewPathToTemplatesDirRoot(projectDir, containingDir)
}

fun viewPathToTemplatesDirRoot(
    projectDir: VirtualFile,
    sourceFile: VirtualFile
): ViewPathPrefix? {
    val paths = mutableListOf<String>()
    var currentDir: VirtualFile? = sourceFile
    var foundTemplatesDir = false
    while (
        currentDir != null &&
        sourceFile != projectDir
    ) {
        val found = isTemplateDir(currentDir)
        if (found) {
            foundTemplatesDir = true
            break
        }
        paths.add(currentDir.name)
        currentDir = currentDir.parent
    }
    if (foundTemplatesDir)
        return ViewPathPrefix(paths.reversed().joinToString(separator = "/") + "/")
    else
        return null
}

fun elementPathPrefix(templatesDir: TemplatesDir): ViewPathPrefix =
    ViewPathPrefix(templatesDir.elementDirName + "/")

fun fullExplicitViewPath(
    viewPathPrefix: ViewPathPrefix,
    renderPath: RenderPath
): String {
    return if (renderPath.isAbsolute)
        renderPath.path.substring(1)
    else
        "${viewPathPrefix.prefix}${renderPath.path}"
}

fun fullImplicitViewPath(
    viewPathPrefix: ViewPathPrefix,
    methodName: String
): String {
    val viewPath = methodName.camelCaseToUnderscore()
    return "${viewPathPrefix.prefix}${viewPath}"
}

fun String.removeImmediateParentDir(dirName: String): String {
    val parts = this.split('/')
    if (parts.size < 2) {
        return this
    }
    val filename = parts.last()
    if (parts[parts.size - 2] != dirName) {
        return this
    }
    return parts.dropLast(2).joinToString("/") + "/$filename"
}
