package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.findRelativeFile
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiFile

/**
 * A directory view files are under, with the conventions of its CakePHP version.
 */
data class TemplatesDir(val directory: VirtualFile, val conventions: ViewConventions)

/**
 * The templates directories of the app whose top source directory is [topDir].
 */
fun mainTemplatesDirs(topDir: TopSourceDirectory): List<TemplatesDir> =
    when (topDir) {
        is AppDirectory -> listOfNotNull(
            findRelativeFile(topDir.directory, "View")?.let { TemplatesDir(it, ViewConventions.CakeTwo) },
        )
        is SrcDirectory -> listOfNotNull(
            findRelativeFile(topDir.directory.parent, "templates")
                ?.let { TemplatesDir(it, ViewConventions.cakeFourAndLater) },
            findRelativeFile(topDir.directory, "Template")?.let { TemplatesDir(it, ViewConventions.cakeThree) },
        )
    }

fun templatesDirectoryOfViewFile(
    project: Project,
    settings: Settings,
    file: VirtualFile
): TemplatesDir? {
    if (!settings.enabled) {
        return null
    }

    val hasCakeFourOrLater = if (settings.cakeThreeOrLaterEnabled) {
        file.name.endsWith("php")
    } else {
        false
    }

    val hasCakeThree = if (settings.cakeThreeOrLaterEnabled) {
        file.name.endsWith(settings.cakeTemplateExtension)
    } else {
        false
    }

    val hasCakeTwo = if (settings.cakeTwoEnabled) {
        file.name.endsWith(settings.cakeTwoTemplateExtension)
    } else {
        false
    }

    val originalFile = file
    var child: VirtualFile? = originalFile.parent ?: return null
    var parent: VirtualFile? = child?.parent
    val projectDir = project.guessProjectDir() ?: return null
    while (child != null && child != projectDir) {
        if (hasCakeFourOrLater && parent?.name == "templates") {
            return TemplatesDir(parent, ViewConventions.cakeFourAndLater)
        } else if (hasCakeThree &&
            parent != null &&
            matchesAppDirectory(parent, settings) &&
            child.name == "Template"
        ) {
            return TemplatesDir(child, ViewConventions.cakeThree)
        } else if (hasCakeTwo) {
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
private fun pluginRootDirectoryFromViewFile(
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

fun isCakeViewFile(project: Project, settings: Settings, file: PsiFile): Boolean =
    templatesDirectoryOfViewFile(project, settings, file) != null

private fun isTemplateDir(currentDir: VirtualFile): Boolean {
    return currentDir.name == "templates" ||
            currentDir.name == "Template" ||
            currentDir.name == "View"
}

/**
 * The directory a relative template name in [sourceFile] is put under when no template path is
 * known, with a trailing slash: the default template path of a controller or cell, and for any
 * other file the directory it is in under its templates directory.
 */
fun defaultPathOfSourceFile(
    projectDir: VirtualFile,
    sourceFile: VirtualFile,
): String? {
    val controllerPath = controllerPathFromControllerFile(sourceFile)
    if (controllerPath != null) {
        return controllerPath.defaultTemplatePath
    }
    val cellPath = cellPathFromCellFile(projectDir, sourceFile)
    if (cellPath != null) {
        return cellPath.defaultTemplatePath
    }

    val containingDir = sourceFile.parent ?: return null
    return directoryInTemplatesDir(projectDir, containingDir)
}

/**
 * The path of the directory [sourceFile] under the templates directory it is in, with a trailing
 * slash, or null when it is in none.
 */
private fun directoryInTemplatesDir(
    projectDir: VirtualFile,
    sourceFile: VirtualFile
): String? {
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
    if (foundTemplatesDir) {
        return paths.reversed().joinToString(separator = "/") + "/"
    } else {
        return null
    }
}
