package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.pluginPrefixOf

private fun String.conditionalCamelCaseToUnderscore(convert: Boolean): String =
    if (convert) {
        this.camelCaseToUnderscore()
    } else {
        this
    }

fun addViewFilenameExtension(
    conventions: ViewConventions,
    name: String,
    settings: Settings,
    convertCase: Boolean
): String =
    "${name.conditionalCamelCaseToUnderscore(convertCase)}.${conventions.templateExtension(settings)}"

/**
 * The template name CakePHP looks up for a name given in code. The part after a plugin prefix
 * is underscored when it has no slash and used as written otherwise. A dotted prefix that names
 * no configured plugin is part of the name.
 */
fun renderedTemplateName(name: String, settings: Settings): String {
    val prefix = settings.pluginPrefixOf(name) ?: return inflectedTemplateName(name)
    return name.substring(0, name.length - prefix.rest.length) + inflectedTemplateName(prefix.rest)
}

/**
 * The template name CakePHP looks up for a name without a plugin prefix: underscored when it
 * has no slash, and as written otherwise.
 */
fun inflectedTemplateName(name: String): String =
    if (name.contains('/')) name else name.camelCaseToUnderscore()

/**
 * The part of a relative template name after its last `..`, which the key of its template always
 * ends with.
 */
fun endOfRelativeName(path: String): String =
    path.split('/').takeLastWhile { it != ".." }.filter { it.isNotEmpty() && it != "." }.joinToString("/")
