package com.daveme.chocolateCakePHP.cake

import com.jetbrains.php.lang.psi.resolve.types.PhpType

/**
 * Whether this type is a controller. An incomplete type is guessed at from the text of its
 * signatures.
 */
fun PhpType.isProbablyControllerClass(): Boolean =
    if (isComplete) {
        types.any { it.isAnyControllerClass() }
    } else {
        types.any { it.contains("Controller", ignoreCase = true) }
    }

/**
 * Whether this type is a cell. An incomplete type is guessed at from the text of its signatures.
 */
fun PhpType.isProbablyCellClass(): Boolean =
    if (isComplete) {
        types.any { it.isAnyCellClass() }
    } else {
        types.any { it.contains("Cell", ignoreCase = true) }
    }

/**
 * Whether this type is a table locator. An incomplete type is guessed at from the text of its
 * signatures.
 */
fun PhpType.isProbablyTableLocatorClass(): Boolean =
    if (isComplete) {
        types.any {
            it.equals("\\Cake\\ORM\\Locator\\LocatorInterface", ignoreCase = true)
        }
    } else {
        types.any { it.contains("Locator", ignoreCase = true) || it.hasGetTableLocatorMethodCall() }
    }

/**
 * Whether this type is the table registry. An incomplete type is guessed at from the text of its
 * signatures.
 */
fun PhpType.isProbablyTableRegistryClass(): Boolean =
    if (isComplete) {
        isDefinitelyTableRegistryClass()
    } else {
        types.any { it.contains("TableRegistry", ignoreCase = true) }
    }

/**
 * Whether this type is complete and is a table.
 */
fun PhpType.isDefinitelyTableClass(): Boolean =
    isComplete && types.any { it.isAnyTableClass() }

/**
 * Whether this type is complete and is the table registry.
 */
private fun PhpType.isDefinitelyTableRegistryClass(): Boolean =
    isComplete && types.any { it.isTableRegistryClass() }

/**
 * Whether this type is a table. An incomplete type is guessed at from the text of its signatures.
 */
fun PhpType.isProbablyTableClass(): Boolean =
    if (isComplete) {
        types.any { it.isAnyTableClass() }
    } else {
        types.any { it.contains("Table", ignoreCase = true) }
    }

/**
 * Whether this type is a select query. An incomplete type is guessed at from the text of its
 * signatures.
 */
fun PhpType.isProbablyQueryObject(): Boolean =
    if (isComplete) {
        types.any { it.isQueryObject() }
    } else {
        types.any { it.contains("Query", ignoreCase = true) }
    }
