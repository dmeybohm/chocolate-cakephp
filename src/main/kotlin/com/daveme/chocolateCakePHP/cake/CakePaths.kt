package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.*
import com.daveme.chocolateCakePHP.files.findRelativeFile
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiFile

//
// This represents either:
//   - the "app" directory in CakePHP 2
//   - the "src" directory in CakePHP 3+
//
sealed interface TopSourceDirectory {
    val directory: VirtualFile
}
class AppDirectory(override val directory: VirtualFile) : TopSourceDirectory
class SrcDirectory(override val directory: VirtualFile) : TopSourceDirectory

/**
 * A directory view files are under, with the conventions of its CakePHP version.
 */
data class TemplatesDir(val directory: VirtualFile, val conventions: ViewConventions)

fun topSourceDirectoryFromSourceFile(settings: Settings, virtualFile: VirtualFile): TopSourceDirectory? {
    val originalFile = virtualFile.parent
    return appOrSrcDirectoryFromSourceFile(settings, originalFile)
}

fun topSourceDirectoryFromSourceFile(settings: Settings, file: PsiFile): TopSourceDirectory? {
    return topSourceDirectoryFromSourceFile(settings, file.virtualFile ?: return null)
}

/**
 * The templates directories of the app whose top source directory is [topDir].
 */
fun mainTemplatesDirs(settings: Settings, topDir: TopSourceDirectory): List<TemplatesDir> {
    val templatesDirs = mutableListOf<TemplatesDir>()
    if (settings.cakeThreeOrLaterEnabled) {
        val srcDir = topDir.directory
        findRelativeFile(srcDir.parent, "templates")?.let {
            templatesDirs.add(TemplatesDir(it, ViewConventions.cakeFourAndLater))
        }
        findRelativeFile(srcDir, "Template")?.let {
            templatesDirs.add(TemplatesDir(it, ViewConventions.cakeThree))
        }
    }
    if (settings.cakeTwoEnabled) {
        findRelativeFile(topDir.directory, "View")?.let {
            templatesDirs.add(TemplatesDir(it, ViewConventions.CakeTwo))
        }
    }
    return templatesDirs
}

fun templatesDirectoryOfViewFile(
    project: Project,
    settings: Settings,
    file: VirtualFile
): TemplatesDir? {
    if (!settings.enabled) {
        return null
    }

    val hasCakeFourOrLater = if (settings.cakeThreeOrLaterEnabled)
        file.name.endsWith("php")
    else
        false

    val hasCakeThree = if (settings.cakeThreeOrLaterEnabled)
        file.name.endsWith(settings.cakeTemplateExtension)
    else
        false

    val hasCakeTwo = if (settings.cakeTwoEnabled)
        file.name.endsWith(settings.cakeTwoTemplateExtension)
    else
        false

    val originalFile = file
    var child: VirtualFile? = originalFile.parent ?: return null
    var parent: VirtualFile? = child?.parent
    val projectDir = project.guessProjectDir() ?: return null
    while (child != null && child != projectDir) {
        if (hasCakeFourOrLater && parent?.name == "templates") {
            return TemplatesDir(parent, ViewConventions.cakeFourAndLater)
        }
        else if (hasCakeThree && parent != null && matchesAppDirectory(parent, settings) && child.name == "Template") {
            return TemplatesDir(child, ViewConventions.cakeThree)
        }
        else if (hasCakeTwo) {
            if (parent != null && matchesCakeTwoAppDirectory(parent, settings) && child.name == "View") {
                return TemplatesDir(child, ViewConventions.CakeTwo)
            }
            // plugins:
            if (child.name == "View") {
                val grandparent = parent?.parent
                val greatGrandparent = grandparent?.parent
                if (greatGrandparent != null && matchesCakeTwoAppDirectory(greatGrandparent, settings)) {
                    return TemplatesDir(child, ViewConventions.CakeTwo)
                }
                if (parent != null && configuredCakeTwoPluginOfDirectory(parent, settings) != null) {
                    return TemplatesDir(child, ViewConventions.CakeTwo)
                }
            }
            // themes:
            // For themed views like app/View/Themed/MyTheme/Movie/view.ctp,
            // the templates directory should be the theme directory (MyTheme),
            // not the Themed directory itself.
            if (parent?.name == "Themed") {
                val grandparent = parent.parent  // View
                val greatGrandparent = grandparent?.parent  // app
                if (grandparent != null && grandparent.name == "View" &&
                    greatGrandparent != null && matchesCakeTwoAppDirectory(greatGrandparent, settings)) {
                    // child is the theme directory (e.g., "MyTheme")
                    return TemplatesDir(child, ViewConventions.CakeTwo)
                }
            }
        }
        child = parent
        parent = parent?.parent
    }

    return null
}

fun templatesDirectoryOfViewFile(
    project: Project,
    settings: Settings,
    file: PsiFile
): TemplatesDir? {
    return templatesDirectoryOfViewFile(
        project,
        settings,
        file.originalFile.virtualFile ?: return null
    )
}

fun pluginRootDirectoryFromTemplatesDir(templatesDir: TemplatesDir): VirtualFile? {
    var directory = templatesDir.directory
    repeat(templatesDir.conventions.templatesDirDepth) {
        directory = directory.parent ?: return null
    }
    return directory
}

/**
 * Gets the contextual root directory from a view file (plugin or app root).
 * For CakePHP 4+, this is the parent of the templates directory.
 * For CakePHP 3, this is the parent of the parent of the Template directory (parent of src).
 * For CakePHP 2, this is the parent of the View directory.
 */
fun pluginRootDirectoryFromViewFile(
    project: Project,
    settings: Settings,
    virtualFile: VirtualFile
): VirtualFile? {
    val templatesDir = templatesDirectoryOfViewFile(project, settings, virtualFile) ?: return null
    return pluginRootDirectoryFromTemplatesDir(templatesDir)
}

/**
 * The application root directory, which configured plugin and theme paths are relative to.
 */
fun appRootDirectoryFromViewFile(
    project: Project,
    settings: Settings,
    virtualFile: VirtualFile
): VirtualFile? {
    pluginRootDirectoryFromViewFile(project, settings, virtualFile) ?: return null
    return settings.rootDirectory
}

/**
 * Check if the directory matches the cakeTwoAppDirectory setting.
 * Handles both simple ("app") and nested ("src/app") paths.
 * For nested paths, verifies the directory hierarchy from bottom to top.
 */
internal fun matchesCakeTwoAppDirectory(directory: VirtualFile, settings: Settings): Boolean {
    return matchesNestedAppDirectory(directory, settings.cakeTwoAppDirectory)
}

/**
 * Check if the directory matches the appDirectory setting (CakePHP 3+).
 * Handles both simple ("src") and nested ("foo/src") paths.
 */
internal fun matchesAppDirectory(directory: VirtualFile, settings: Settings): Boolean {
    return matchesNestedAppDirectory(directory, settings.appDirectory)
}

/**
 * Check if a directory matches a potentially nested path.
 * For "src/app", verifies the directory is "app" and its parent is "src".
 */
private fun matchesNestedAppDirectory(directory: VirtualFile, appDirPath: String): Boolean {
    if (!appDirPath.contains("/")) {
        // Simple case: just compare the directory name
        return directory.name == appDirPath
    }
    // Nested case: verify the path from bottom to top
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

private fun appOrSrcDirectoryFromSourceFile(
    settings: Settings,
    dir: VirtualFile?
): TopSourceDirectory? {
    var child: VirtualFile? = dir
    while (child != null) {
        if (settings.cakeThreeOrLaterEnabled) {
            val appDirChild = findRelativeFile(child, settings.appDirectory)
            if (appDirChild != null) {
                return SrcDirectory(appDirChild)
            }
        }
        if (settings.cakeTwoEnabled) {
            if (matchesCakeTwoAppDirectory(child, settings)) {
                return AppDirectory(child)
            }
        }
        child = child.parent
    }
    return null
}


fun isCakeViewFile(project: Project, settings: Settings, file: PsiFile): Boolean =
    templatesDirectoryOfViewFile(project, settings, file) != null

fun isCakeControllerFile(file: VirtualFile): Boolean {
   return file.nameWithoutExtension.endsWith("Controller")
}

fun isCakeControllerFile(file: PsiFile): Boolean {
    val virtualFile = file.virtualFile ?: return false
    return isCakeControllerFile(virtualFile)
}

data class ViewFilePathInfo(
    val templateDirPath: String, // relative to project root.
    val viewFilename: String,
)

fun viewFilePathInfoFromPath(viewFilePath: String): ViewFilePathInfo? {
    val pathPartsList = viewFilePath.split("/".toRegex())
    if (pathPartsList.size < 2) {
        return null
    }
    val lastElements = pathPartsList.takeLast(1)
    val templateDir = pathPartsList.dropLast(1)
    return ViewFilePathInfo(
        templateDirPath = templateDir.joinToString("/"),
        viewFilename = lastElements.first()
    )
}
