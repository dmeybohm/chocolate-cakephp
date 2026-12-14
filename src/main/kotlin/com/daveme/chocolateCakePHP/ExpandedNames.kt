package com.daveme.chocolateCakePHP

/**
 * The most names one string or concatenation is expanded to.
 */
const val MAX_EXPANDED_NAMES = 8

/**
 * A name built from one value of each part of a string, with the values it was built from.
 */
data class ExpandedName<T>(val name: String, val values: List<T>)

/**
 * Every name built by taking one value of each of [parts] in order and joining the [textOf]
 * each, leaving out a name that is empty or ends in `/`, which names no file. Empty when a part
 * has no values, or when the parts can give more than [MAX_EXPANDED_NAMES] different names.
 */
fun <T> expandNames(parts: List<List<T>>, textOf: (T) -> String): List<ExpandedName<T>> {
    var count = 1
    for (part in parts) {
        count *= part.distinctBy(textOf).size
        if (count == 0 || count > MAX_EXPANDED_NAMES) {
            return emptyList()
        }
    }
    var combinations = listOf(emptyList<T>())
    for (part in parts) {
        combinations = combinations.flatMap { picked -> part.map { picked + it } }
    }
    return combinations
        .map { values -> ExpandedName(values.joinToString("") { textOf(it) }, values) }
        .filter { it.name.isNotEmpty() && !it.name.endsWith("/") }
}
