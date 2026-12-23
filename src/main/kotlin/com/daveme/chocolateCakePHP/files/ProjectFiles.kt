package com.daveme.chocolateCakePHP.files

import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import java.io.IOException

/**
 * The PSI files of [files] without repeats, leaving out a file that has none.
 */
fun virtualFilesToPsiFiles(project: Project, files: Collection<VirtualFile>): Collection<PsiFile> {
    val psiFiles = LinkedHashSet<PsiFile>()
    val psiManager = PsiManager.getInstance(project)

    for (file in files) {
        val psiFile = psiManager.findFile(file)
        if (psiFile != null) {
            psiFiles.add(psiFile)
        }
    }

    return psiFiles
}

/**
 * The file or directory at [childPath] under [dir], or null when there is none.
 */
fun findRelativeFile(dir: VirtualFile?, childPath: String): VirtualFile? {
    if (dir == null) {
        return null
    }
    val pathPartsList = childPath.split("/".toRegex())
    val pathPartsArray = pathPartsList.filter { it.isNotEmpty() }.toTypedArray()
    return VfsUtil.findRelativeFile(dir, *pathPartsArray)
}

/**
 * The directory a configured path names under [rootDirectory], or null for a blank path, which
 * names no directory.
 */
fun configuredDirectory(rootDirectory: VirtualFile?, path: String): VirtualFile? {
    if (path.trim('/').isBlank()) {
        return null
    }
    return findRelativeFile(rootDirectory, path)
}

/**
 * The path from [projectRoot] to [target], which is under it, or empty for the root itself.
 */
fun pathRelativeToProjectRoot(
    projectRoot: VirtualFile,
    target: VirtualFile
): String {
    if (target == projectRoot) {
        return ""
    }
    var dir : VirtualFile? = target.parent
    val pathNames = mutableListOf(target.name)
    while (dir != null && dir != projectRoot) {
        pathNames.add(dir.name)
        dir = dir.parent
    }
    pathNames.reverse()
    return pathNames.joinToString("/")
}

/**
 * The directory at [relativePath] under [baseDir], created if it is missing, or null when it cannot
 * be created.
 */
fun createDirectoriesIfMissing(baseDir: VirtualFile, relativePath: String): VirtualFile? {
    return try {
        VfsUtil.createDirectoryIfMissing(baseDir, relativePath)
    } catch (e: IOException) {
        null
    }
}
