package com.daveme.chocolateCakePHP.cake

import com.jetbrains.php.lang.psi.resolve.types.PhpType

/**
 * Whether this type is a controller. An incomplete type is guessed at from the text of its
 * signatures.
 */
fun PhpType.isProbablyControllerClass(): Boolean =
    if (this.isComplete) {
        this.types.any { it.isAnyControllerClass() }
    } else {
        this.types.any { it.contains("Controller", ignoreCase = true) }
    }

/**
 * Whether this type is a cell. An incomplete type is guessed at from the text of its signatures.
 */
fun PhpType.isProbablyCellClass(): Boolean =
    if (this.isComplete) {
        this.types.any { it.isAnyCellClass() }
    } else {
        this.types.any { it.contains("Cell", ignoreCase = true) }
    }

/**
 * Whether this type is a table locator. An incomplete type is guessed at from the text of its
 * signatures.
 */
fun PhpType.isProbablyTableLocatorClass(): Boolean =
    if (this.isComplete) {
        this.types.any {
            it.equals("\\Cake\\ORM\\Locator\\LocatorInterface", ignoreCase = true)
        }
    } else {
        this.types.any { it.contains("Locator", ignoreCase = true) ||
                it.hasGetTableLocatorMethodCall()
        }
    }

/**
 * Whether this type is the table registry. An incomplete type is guessed at from the text of its
 * signatures.
 */
fun PhpType.isProbablyTableRegistryClass(): Boolean =
    if (this.isComplete) {
        this.isDefinitelyTableRegistryClass()
    } else {
        this.types.any { it.contains("TableRegistry", ignoreCase = true) }
    }

/**
 * Whether this type is complete and is a table.
 */
fun PhpType.isDefinitelyTableClass(): Boolean =
    this.isComplete && this.types.any { it.isAnyTableClass() }

/**
 * Whether this type is complete and is the table registry.
 */
private fun PhpType.isDefinitelyTableRegistryClass(): Boolean =
    this.isComplete && this.types.any { it.isTableRegistryClass() }

/**
 * Whether this type is a table. An incomplete type is guessed at from the text of its signatures.
 */
fun PhpType.isProbablyTableClass(): Boolean =
    if (this.isComplete) {
        this.types.any { it.isAnyTableClass() }
    } else {
        this.types.any { it.contains("Table", ignoreCase = true) }
    }

/**
 * Whether this type is a select query. An incomplete type is guessed at from the text of its
 * signatures.
 */
fun PhpType.isProbablyQueryObject(): Boolean =
    if (this.isComplete) {
        this.types.any { it.isQueryObject() }
    } else {
        this.types.any { it.contains("Query", ignoreCase = true) }
    }
