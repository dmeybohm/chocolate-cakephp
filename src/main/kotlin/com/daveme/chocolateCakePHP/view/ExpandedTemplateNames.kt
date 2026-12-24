package com.daveme.chocolateCakePHP.view

/**
 * The most names one string or concatenation is expanded to.
 */
const val MAX_EXPANDED_TEMPLATE_NAMES = 8

/**
 * A name built from one text of each part of a string, with the values that give those texts.
 */
data class ExpandedTemplateName<T>(val name: String, val values: List<T>)

/**
 * Every name built by taking one text of each of [parts] in order and joining them, where the
 * texts of a part are the [textOf] each of its values. Values of a part with the same text are
 * taken together. A name that is empty or ends in `/`, which names no file, is left out. Empty
 * when a part has no values, or when the parts can give more than [MAX_EXPANDED_TEMPLATE_NAMES] names.
 */
fun <T> expandTemplateNames(parts: List<List<T>>, textOf: (T) -> String): List<ExpandedTemplateName<T>> {
    val textsOfParts = parts.map { part -> part.groupBy(textOf).entries }
    var count = 1
    for (texts in textsOfParts) {
        count *= texts.size
        if (count == 0 || count > MAX_EXPANDED_TEMPLATE_NAMES) {
            return emptyList()
        }
    }
    var combinations = listOf(emptyList<Map.Entry<String, List<T>>>())
    for (texts in textsOfParts) {
        combinations = combinations.flatMap { picked -> texts.map { picked + it } }
    }
    return combinations
        .map { picked -> ExpandedTemplateName(picked.joinToString("") { it.key }, picked.flatMap { it.value }) }
        .filter { it.name.isNotEmpty() && !it.name.endsWith("/") }
}
