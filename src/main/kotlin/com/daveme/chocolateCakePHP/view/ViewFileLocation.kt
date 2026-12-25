package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.cake.TemplatesDir
import com.daveme.chocolateCakePHP.core.findRelativeFile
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

/**
 * The places the view files of an action or a template name are or could be created, the default first.
 */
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

/**
 * Every place the view files of [resolutions] can be created at, spelled out in full when one
 * resolution has several, or null when there are none.
 */
fun createLocationsOf(resolutions: List<ViewCallResolution>): ViewFileLocations? {
    val paths = resolutions.flatMap { resolution ->
        val paths = resolution.createLocations
        if (paths.size > 1) paths.map { it.copy(label = it.fullPath) } else paths
    }
    if (paths.isEmpty()) {
        return null
    }
    return ViewFileLocations(
        defaults = listOf(paths.first()),
        others = paths.drop(1),
        dataViews = emptyList(),
    )
}
