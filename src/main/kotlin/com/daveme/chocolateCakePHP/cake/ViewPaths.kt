package com.daveme.chocolateCakePHP.cake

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
