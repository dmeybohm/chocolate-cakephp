package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.cake.joinViewPath

/**
 * The path under a templates directory that a view renders relative names from.
 */
sealed interface TemplatePath {

    /**
     * The template path [path], as written.
     */
    data class Known(val path: String) : TemplatePath {
        /**
         * The directory a relative name is under, with a trailing slash, or empty at the root.
         */
        val directory: String get() = joinViewPath(path).let { if (it.isEmpty()) "" else "$it/" }

        /**
         * The context of a name rendered from this path, by the controller [controllerName] in
         * [plugin], or by a cell or in the app when null.
         */
        fun context(structure: TemplateDirStructure, plugin: String?, controllerName: String?): TemplateContext =
            TemplateContext(structure, plugin, listOf(path), directory, controllerName)
    }

    /**
     * A template path that is set to something the code does not say.
     */
    object Unreadable : TemplatePath
}
