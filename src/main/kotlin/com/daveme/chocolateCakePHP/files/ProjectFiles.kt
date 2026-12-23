package com.daveme.chocolateCakePHP.files

import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import java.io.IOException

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

fun pathRelativeToProject(project: Project, virtualFile: VirtualFile): String? {
    val projectVirtualFile = project.guessProjectDir() ?: return null
    return pathRelativeToProjectRoot(projectVirtualFile, virtualFile)
}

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

fun createDirectoriesIfMissing(baseDir: VirtualFile, relativePath: String): VirtualFile? {
    return try {
        VfsUtil.createDirectoryIfMissing(baseDir, relativePath)
    } catch (e: IOException) {
        null
    }
}
