package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.removeFromEnd
import com.daveme.chocolateCakePHP.core.removeFromStart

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
