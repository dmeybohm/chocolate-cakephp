package com.daveme.chocolateCakePHP

import java.util.*

/**
 * A path typed into the settings, with backslashes taken as path separators.
 */
fun String.pathNormalize(): String =
    this.replace('\\', '/')

fun String.startsWithUppercaseCharacter(): Boolean =
    this.isNotEmpty() && Character.isUpperCase(this[0])

fun String.substringOrNull(startIndex: Int, endIndex: Int = length): String? {
    return if (startIndex in 0..length && endIndex in startIndex..length) {
        substring(startIndex, endIndex)
    } else {
        null
    }
}

fun String.removeFromEnd(end: String, ignoreCase: Boolean = false): String =
    if (end == "" || !this.endsWith(end, ignoreCase))
        this
    else
        this.substring(0, this.length - end.length)

fun String.removeFromStart(start: String, ignoreCase: Boolean = false): String =
    if (start == "" || !this.startsWith(start, ignoreCase = ignoreCase))
        this
    else
        this.substring(start.length)

fun String.isAnyControllerClass(): Boolean =
    this.endsWith("Controller", ignoreCase = true)

fun String.isAnyCellClass(): Boolean =
    this.endsWith("Cell", ignoreCase = true)

fun String.isAnyTableClass(): Boolean =
    this.endsWith("Table", ignoreCase = true)

fun String.isTableRegistryClass(): Boolean =
    this.equals("\\Cake\\ORM\\TableRegistry", ignoreCase = true)

fun String.tableToEntityClass(): String {
    val parts = this.removeFromEnd("Table", ignoreCase = true)
        .split('\\')
    if (parts.size < 2) {
        return this
    }
    val last = parts.last().singularize()
    val newParts = parts.dropLast(2) + "Entity" + last
    return newParts.joinToString("\\" )
}

/**
 * The conventional table class of an entity class, or null if the class is not in an `Entity`
 * namespace.
 */
fun String.entityToTableClass(): String? {
    val parts = this.split('\\')
    if (parts.size < 2 || !parts[parts.size - 2].equals("Entity", ignoreCase = true)) {
        return null
    }
    return (parts.dropLast(2) + "Table" + "${parts.last().pluralize()}Table").joinToString("\\")
}

fun String.isTableLocatorInterface(): Boolean =
    this.equals("\\Cake\\ORM\\Locator\\LocatorInterface", ignoreCase = true)

fun String.isTopLevelTableClass(): Boolean =
    this.equals("\\Cake\\ORM\\Table", ignoreCase = true)

fun String.isQueryObject(): Boolean =
    this.equals("\\Cake\\ORM\\Query\\SelectQuery", ignoreCase = true) ||  // CakePHP 5
            this.equals("\\Cake\\ORM\\Query", ignoreCase = true) ||               // CakePHP 3/4
            this.equals("\\Cake\\Database\\Query\\SelectQuery", ignoreCase = true) ||  // CakePHP 5 base
            this.equals("\\Cake\\Database\\Query", ignoreCase = true)             // CakePHP 3

fun String.hasGetTableLocatorMethodCall(): Boolean =
    this.contains(".getTableLocator", ignoreCase = true)

fun String.hasFetchTableMethodCall(): Boolean =
    this.contains(".fetchTable", ignoreCase = true)

fun String.hasTableRegistryGetCall(): Boolean =
    this.contains("TableRegistry.get", ignoreCase = true)

fun String.absoluteClassName(): String =
    if (this.startsWith("\\"))
        this
    else
        "\\${this}"

fun String.controllerBaseName(): String? =
    if (!endsWith("Controller"))
        null
    else
        substring(0, length - "Controller".length)

val matchUpperCase = Regex("([A-Z])")
fun String.camelCaseToUnderscore(): String {
    val removeFirst = this.isNotEmpty() && this[0].isUpperCase()
    val result = matchUpperCase.replace(this, "_$1")
    return if (removeFirst)
        result.substring(1).lowercase()
    else
        result.lowercase()
}

fun String.conditionalCamelCaseToUnderscore(convert: Boolean): String =
    if (convert)
        this.camelCaseToUnderscore()
    else
        this


fun String.latinCapitalize(): String {
    return replaceFirstChar {
        if (it.isLowerCase())
            it.titlecase(Locale.US)
        else
            it.toString()
    }
}

fun String.underscoreToCamelCase(): String {
    return this.split('_')
        .mapIndexed { index, s ->
            if (index == 0) s
            else s.latinCapitalize()
        }
        .joinToString("")
}

fun String.underscoreToCamelCaseViewFile(cakeVersion: Int): String =
    if (cakeVersion > 2)
        this.underscoreToCamelCase()
    else
        this

fun String.mneumonicEscape(): String =
    this.replace("_", "__")

fun String.singularize(): String {
    return Inflector.singularize(this)
}

fun String.pluralize(): String {
    return Inflector.pluralize(this)
}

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
