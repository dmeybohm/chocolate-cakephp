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
sealed interface ActionOwnerPath {
    val defaultTemplatePath: String
}

data class ControllerPath(
    val name: String,
    val prefix: String
) : ActionOwnerPath {
    override val defaultTemplatePath: String get() =
        listOf(prefix, name).filter { it.isNotEmpty() }.joinToString("") { "$it/" }
}

data class ViewFileLocations(
    val defaults: List<ViewFileLocation>,
    val others: List<ViewFileLocation>,
    val dataViews: List<ViewFileLocation>,
) {
    val default: ViewFileLocation =
        defaults.first()

    val all: Sequence<ViewFileLocation>
        get() = defaults.asSequence() +
                others.asSequence() +
                dataViews.asSequence()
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

fun actionOwnerPathFromFile(project: Project, settings: Settings, file: VirtualFile): ActionOwnerPath? {
    controllerPathFromControllerFile(file)?.let { return it }
    if (!settings.cakeThreeOrLaterEnabled) {
        return null
    }
    val projectDir = project.guessProjectDir() ?: return null
    return cellPathFromCellFile(projectDir, file)
}

data class ViewFileLocation(
    val label: String,
    val templatesDirPath: String,
    val prefix: String,
    val relativePath: String,
    val altLabel: String = "",
) {
    val pathInTemplatesDir: String
        get() = "${prefix}${relativePath}"

    val fullPath: String
        get() = "${templatesDirPath}/${pathInTemplatesDir}"

    fun toVirtualFile(templatesDir: TemplatesDir): VirtualFile? =
        findRelativeFile(templatesDir.directory, this.pathInTemplatesDir)
}
