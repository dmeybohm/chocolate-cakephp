package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.core.Settings
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.vfs.VirtualFile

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
