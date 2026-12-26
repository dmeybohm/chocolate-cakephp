package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.findRelativeFile
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiFile

/**
 * The directory the classes of an app or plugin are under: the app directory or the plugin's own
 * in CakePHP 2, and the `src` directory in CakePHP 3 and later.
 */
sealed interface TopSourceDir {
    val directory: VirtualFile
}
class AppDir(override val directory: VirtualFile) : TopSourceDir
class SrcDir(override val directory: VirtualFile) : TopSourceDir

fun topSourceDirFromSourceFile(settings: Settings, virtualFile: VirtualFile): TopSourceDir? {
    val originalFile = virtualFile.parent
    return appOrSrcDirFromSourceFile(settings, originalFile)
}

fun topSourceDirFromSourceFile(settings: Settings, file: PsiFile): TopSourceDir? {
    return topSourceDirFromSourceFile(settings, file.virtualFile ?: return null)
}

/**
 * Check if the directory matches the cakeTwoAppDir setting.
 * Handles both simple ("app") and nested ("src/app") paths.
 * For nested paths, verifies the directory hierarchy from bottom to top.
 */
internal fun matchesCakeTwoAppDir(settings: Settings, directory: VirtualFile): Boolean =
    matchesNestedAppDir(directory, settings.cakeTwoAppDir)

/**
 * Check if the directory matches the appDir setting (CakePHP 3+).
 * Handles both simple ("src") and nested ("foo/src") paths.
 */
internal fun matchesAppDir(settings: Settings, directory: VirtualFile): Boolean =
    matchesNestedAppDir(directory, settings.appDir)

/**
 * Check if a directory matches a potentially nested path.
 * For "src/app", verifies the directory is "app" and its parent is "src".
 */
private fun matchesNestedAppDir(directory: VirtualFile, appDirPath: String): Boolean {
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

private fun appOrSrcDirFromSourceFile(
    settings: Settings,
    dir: VirtualFile?
): TopSourceDir? {
    var child: VirtualFile? = dir
    while (child != null) {
        if (settings.cakeThreeOrLaterEnabled) {
            val appDirChild = findRelativeFile(child, settings.appDir)
            if (appDirChild != null) {
                return SrcDir(appDirChild)
            }
        }
        if (settings.cakeTwoEnabled) {
            if (matchesCakeTwoAppDir(settings, child) ||
                configuredCakeTwoPluginOfDir(settings, child) != null
            ) {
                return AppDir(child)
            }
        }
        child = child.parent
    }
    return null
}
