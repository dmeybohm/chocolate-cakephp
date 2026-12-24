package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.findRelativeFile
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiFile

/**
 * The directory the classes of an app or plugin are under: the app directory or the plugin's own
 * in CakePHP 2, and the `src` directory in CakePHP 3 and later.
 */
sealed interface TopSourceDirectory {
    val directory: VirtualFile
}
class AppDirectory(override val directory: VirtualFile) : TopSourceDirectory
class SrcDirectory(override val directory: VirtualFile) : TopSourceDirectory

fun topSourceDirectoryFromSourceFile(settings: Settings, virtualFile: VirtualFile): TopSourceDirectory? {
    val originalFile = virtualFile.parent
    return appOrSrcDirectoryFromSourceFile(settings, originalFile)
}

fun topSourceDirectoryFromSourceFile(settings: Settings, file: PsiFile): TopSourceDirectory? {
    return topSourceDirectoryFromSourceFile(settings, file.virtualFile ?: return null)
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
            if (matchesCakeTwoAppDirectory(child, settings) ||
                configuredCakeTwoPluginOfDirectory(child, settings) != null
            ) {
                return AppDirectory(child)
            }
        }
        child = child.parent
    }
    return null
}
