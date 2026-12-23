package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.pluginPrefixOf

fun String.underscoreToCamelCaseViewFile(cakeVersion: Int): String =
    if (cakeVersion > 2)
        this.underscoreToCamelCase()
    else
        this

/**
 * Join view path segments and normalize:
 * - trims whitespace
 * - removes leading/trailing slashes in segments
 * - collapses repeated slashes
 *
 * Examples:
 *  joinViewPath("Admin/Users", "edit") -> "Admin/Users/edit"
 *  joinViewPath("/Admin//Users/", "/edit/") -> "Admin/Users/edit"
 *  joinViewPath("", "index") -> "index"
 */
fun joinViewPath(vararg segments: String?): String {
    val cleaned = segments.asSequence()
        .filterNotNull()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .flatMap { seg ->
            // split to remove accidental doubles inside a single segment
            seg.split('/').asSequence()
        }
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .toList()
    if (cleaned.isEmpty()) return ""
    return cleaned.joinToString("/")
}

/**
 * [path] with its `.`, `..` and empty parts resolved as text, or null when it goes above the
 * directory it is relative to, or its last part names no file.
 */
fun resolveViewPath(path: String): String? {
    val parts = path.split('/')
    if (parts.last() in listOf("", ".", "..")) {
        return null
    }
    val resolved = mutableListOf<String>()
    for (part in parts) {
        when (part) {
            "", "." -> continue
            ".." -> resolved.removeLastOrNull() ?: return null
            else -> resolved += part
        }
    }
    return resolved.joinToString("/")
}

fun addViewFilenameExtension(
    templatesDirectory: TemplatesDir,
    name: String,
    settings: Settings,
    convertCase: Boolean
): String {
    return when (templatesDirectory) {
        is CakeFourAndLaterTemplatesDir ->
            "${name.conditionalCamelCaseToUnderscore(convertCase)}.php" // cake 4+
        is CakeThreeTemplatesDir ->
            "${name.conditionalCamelCaseToUnderscore(convertCase)}.${settings.cakeTemplateExtension}"
        is CakeTwoTemplatesDir ->
            "${name.conditionalCamelCaseToUnderscore(convertCase)}.${settings.cakeTwoTemplateExtension}"
    }

}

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
 * The templates a template name with no plugin prefix can name when the view builder can have
 * any of [paths], or none of them: the name under each path, then the name itself. An absolute
 * name is kept as it is.
 */
fun templateNamesUnderPaths(name: String, paths: List<String>): List<String> =
    if (paths.isEmpty() || name.startsWith('/'))
        listOf(name)
    else
        paths.map { "/" + joinViewPath(it, name) } + name
