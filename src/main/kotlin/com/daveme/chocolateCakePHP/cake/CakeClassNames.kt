package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.php.removeFromEnd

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

fun String.controllerBaseName(): String? =
    if (!endsWith("Controller"))
        null
    else
        substring(0, length - "Controller".length)
