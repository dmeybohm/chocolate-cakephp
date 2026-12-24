package com.daveme.chocolateCakePHP.model

/**
 * The namespace of types that name no real class, and carry metadata in their names instead. The
 * plugin's author has `Best` registered on packagist.org, so no package should use it.
 */
private const val PLUGIN_SPECIFIC_NAMESPACE = "\\Best\\ChocolateCakePHP"

/**
 * The start of a type that marks which table a query was built from. The table class follows it, so
 * PhpStorm's own types keep track of the table.
 */
private const val QUERY_BUILDER_PREFIX = "${PLUGIN_SPECIFIC_NAMESPACE}\\QueryBuilder"

/**
 * The type that marks a query as built from this table class.
 */
fun String.wrapInPluginSpecificTypeForQueryBuilder(): String =
    QUERY_BUILDER_PREFIX + this

/**
 * The table class this type marks a query as built from, or the type unchanged if it is not such a
 * type.
 */
fun String.unwrapFromPluginSpecificTypeForQueryBuilder(): String =
    if (this.startsWith(QUERY_BUILDER_PREFIX)) {
        this.substring(QUERY_BUILDER_PREFIX.length)
    } else {
        this
    }

/**
 * Whether this type marks which table a query was built from.
 */
fun String.isPluginSpecificTypeForQueryBuilder(): Boolean =
    this.startsWith(QUERY_BUILDER_PREFIX)
