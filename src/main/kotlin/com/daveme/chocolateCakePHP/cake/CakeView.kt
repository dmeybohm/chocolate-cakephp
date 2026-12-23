package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.*
import com.daveme.chocolateCakePHP.files.findRelativeFile
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiFile

/**
 * A class whose actions render templates under a path of their own: a controller or a cell.
 */
sealed interface ViewOwnerPath {
    val viewPath: String
}

data class ControllerPath(
    val name: String,
    val prefix: String
) : ViewOwnerPath {
    override val viewPath: String get() =
        listOf(prefix, name).filter { it.isNotEmpty() }.joinToString("") { "$it/" }
}

data class TemplatesDirWithPath(
    val templatesDir: TemplatesDir,
    val templatesPath: String
)

data class AllViewPaths(
    val defaultViewPaths: List<ViewPath>,
    val otherViewPaths: List<ViewPath>,
    val dataViewPaths: List<ViewPath>,
) {
    val defaultViewPath: ViewPath =
        defaultViewPaths.first()

    val all: Sequence<ViewPath>
        get() = defaultViewPaths.asSequence() +
                otherViewPaths.asSequence() +
                dataViewPaths.asSequence()
}

fun controllerPathFromControllerFile(controllerFile: VirtualFile): ControllerPath? {
    val baseName = controllerFile.nameWithoutExtension.controllerBaseName()
    if (baseName.isNullOrEmpty()) {
        return null
    }
    var parent : VirtualFile? = controllerFile.parent
    val prefix = mutableListOf<String>()
    while (parent != null && parent.name != "Controller") {
        prefix.add(parent.name)
        parent = parent.parent
    }
    return ControllerPath(
        prefix = prefix.reversed().joinToString("/"),
        name = baseName
    )
}

fun viewOwnerPathFromFile(project: Project, settings: Settings, file: VirtualFile): ViewOwnerPath? {
    controllerPathFromControllerFile(file)?.let { return it }
    if (!settings.cakeThreeOrLaterEnabled) {
        return null
    }
    val projectDir = project.guessProjectDir() ?: return null
    return cellPathFromCellFile(projectDir, file)
}

data class ViewPath(
    val label: String,
    val templatePath: String,
    val prefix: String,
    val relativePath: String,
    val altLabel: String = "",
) {
    val pathWithoutTemplate: String
        get() = "${prefix}${relativePath}"

    val fullPath: String
        get() = "${templatePath}/${pathWithoutTemplate}"

    fun toVirtualFile(templatesDir: TemplatesDir): VirtualFile? =
        findRelativeFile(templatesDir.directory, this.pathWithoutTemplate)
}
