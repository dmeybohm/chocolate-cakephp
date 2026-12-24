package com.daveme.chocolateCakePHP.cake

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
        val directory: String get() = joinTemplateKey(path).let { if (it.isEmpty()) "" else "$it/" }

        /**
         * The context of a name rendered from this path, by the controller [controllerName] in
         * [plugin], or by a cell or in the app when null.
         */
        fun context(conventions: ViewConventions, plugin: String?, controllerName: String?): TemplateContext =
            TemplateContext(conventions, plugin, listOf(path), directory, controllerName)
    }

    /**
     * A template path that is set to something the code does not say.
     */
    object Unreadable : TemplatePath
}

/**
 * What a view knows, when it renders, of where a template name it is given is.
 */
data class TemplateContext(
    /**
     * The conventions of the class or view file the name is given in.
     */
    val conventions: ViewConventions,
    /**
     * The plugin of the class or view file, or null for the app.
     */
    val plugin: String?,
    /**
     * The template paths the code can have set, as written, the last one first.
     */
    val templatePaths: List<String>,
    /**
     * The path a relative name is under when no template path is set, such as `Movie/`.
     */
    val defaultPath: String,
    /**
     * The name of the controller, which a template path is compared with, or null outside a
     * controller.
     */
    val controllerName: String? = null,
)

/**
 * The view builder methods that set the template path, the second on CakePHP 3 only, where it is a
 * getter without an argument.
 */
val templatePathSetterMethods = setOf("setTemplatePath", "templatePath")
