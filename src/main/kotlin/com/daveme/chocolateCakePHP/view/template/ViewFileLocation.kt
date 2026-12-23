package com.daveme.chocolateCakePHP.view.template

import com.daveme.chocolateCakePHP.cake.TemplatesDir
import com.daveme.chocolateCakePHP.files.findRelativeFile
import com.intellij.openapi.vfs.VirtualFile

/**
 * A place where a view file is or could be created.
 */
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
