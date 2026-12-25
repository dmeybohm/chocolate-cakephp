package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.pluginPrefixOf
import com.daveme.chocolateCakePHP.core.removeFromEnd
import com.daveme.chocolateCakePHP.core.removeFromStart

private fun String.conditionalCamelCaseToUnderscore(convert: Boolean): String =
    if (convert) {
        this.camelCaseToUnderscore()
    } else {
        this
    }

/**
 * Join the segments of a template key and normalize:
 * - trims whitespace
 * - removes leading/trailing slashes in segments
 * - collapses repeated slashes
 *
 * Examples:
 *  joinTemplateKey("Admin/Users", "edit") -> "Admin/Users/edit"
 *  joinTemplateKey("/Admin//Users/", "/edit/") -> "Admin/Users/edit"
 *  joinTemplateKey("", "index") -> "index"
 */
fun joinTemplateKey(vararg segments: String?): String {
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
fun resolveTemplateKey(path: String): String? {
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
 * The template key of the view file at the path [filename] under [templatesDirectory]. A data
 * view has the key of the template it goes with.
 */
fun templateKeyOfPath(
    templatesDirectory: TemplatesDir,
    settings: Settings,
    filename: String
): String {
    val extension = "." + templatesDirectory.conventions.templateExtension(settings)
    var result = filename
        .removeFromStart(templatesDirectory.directory.path)
        .removeFromStart("/")
        .removeFromEnd(extension, ignoreCase = true)
    for (dataViewExtension in settings.dataViewExtensions) {
        val next = result.removeImmediateParentDir(dataViewExtension)
        if (next != result) {
            result = next
            break
        }
    }
    return result
}

/**
 * The template key of the template name [name] under [directory], which has a trailing slash.
 * An absolute name is a key from the templates directory.
 */
fun templateKeyOfName(directory: String, name: String): String =
    if (name.startsWith("/")) {
        name.substring(1)
    } else {
        "$directory$name"
    }

/**
 * The template key of the template the action [action] renders by default, under [defaultPath].
 */
fun templateKeyOfAction(defaultPath: String, action: String): String =
    "$defaultPath${action.camelCaseToUnderscore()}"

/**
 * This path without the directory its file is in, when that directory is [dirName].
 */
fun String.removeImmediateParentDir(dirName: String): String {
    val parts = this.split('/')
    if (parts.size < 2) {
        return this
    }
    val filename = parts.last()
    if (parts[parts.size - 2] != dirName) {
        return this
    }
    return parts.dropLast(2).joinToString("/") + "/$filename"
}

/**
 * The part of a relative template name after its last `..`, which the key of its template always
 * ends with.
 */
fun endOfRelativeName(path: String): String =
    path.split('/').takeLastWhile { it != ".." }.filter { it.isNotEmpty() && it != "." }.joinToString("/")
