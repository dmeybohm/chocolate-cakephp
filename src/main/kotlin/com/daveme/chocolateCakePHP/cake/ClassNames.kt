package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.core.removeFromEnd

const val CONTROLLER_PARENT_CLASS = "\\Cake\\Controller\\Controller"
const val CELL_PARENT_CLASS = "\\Cake\\View\\Cell"
const val TABLE_PARENT_CLASS = "\\Cake\\ORM\\Table"
const val HELPER_PARENT_CLASS = "\\Cake\\View\\Helper"
const val COMPONENT_PARENT_CLASS = "\\Cake\\Controller\\Component"
const val VIEW_CLASS = "\\Cake\\View\\View"

/**
 * Whether this class is a controller, going by its name.
 */
fun String.isAnyControllerClass(): Boolean =
    this.endsWith("Controller", ignoreCase = true)

/**
 * Whether this class is a cell, going by its name.
 */
fun String.isAnyCellClass(): Boolean =
    this.endsWith("Cell", ignoreCase = true)

/**
 * Whether this class is a table, going by its name.
 */
fun String.isAnyTableClass(): Boolean =
    this.endsWith("Table", ignoreCase = true)

fun String.isTableRegistryClass(): Boolean =
    this.equals("\\Cake\\ORM\\TableRegistry", ignoreCase = true)

/**
 * The conventional entity class of a table class, such as `\App\Model\Entity\Movie` for
 * `\App\Model\Table\MoviesTable`.
 */
fun String.tableToEntityClass(): String {
    val parts = this.removeFromEnd("Table", ignoreCase = true)
        .split('\\')
    if (parts.size < 2) {
        return this
    }
    val last = parts.last().singularize()
    val newParts = parts.dropLast(2) + "Entity" + last
    return newParts.joinToString("\\")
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

/**
 * Whether this class is the framework's own table class, which every table extends.
 */
fun String.isTopLevelTableClass(): Boolean =
    this.equals(TABLE_PARENT_CLASS, ignoreCase = true)

/**
 * Whether this class is one of the framework's select queries, in any version.
 */
fun String.isQueryObject(): Boolean =
    this.equals("\\Cake\\ORM\\Query\\SelectQuery", ignoreCase = true) ||  // CakePHP 5
            this.equals("\\Cake\\ORM\\Query", ignoreCase = true) ||               // CakePHP 3/4
            this.equals("\\Cake\\Database\\Query\\SelectQuery", ignoreCase = true) ||  // CakePHP 5 base
            this.equals("\\Cake\\Database\\Query", ignoreCase = true)             // CakePHP 3

/**
 * Whether this type signature has a call to `getTableLocator()` in it.
 */
fun String.hasGetTableLocatorMethodCall(): Boolean =
    this.contains(".getTableLocator", ignoreCase = true)

/**
 * Whether this type signature has a call to `fetchTable()` in it.
 */
fun String.hasFetchTableMethodCall(): Boolean =
    this.contains(".fetchTable", ignoreCase = true)

/**
 * Whether this type signature has a call to `TableRegistry::get()` in it.
 */
fun String.hasTableRegistryGetCall(): Boolean =
    this.contains("TableRegistry.get", ignoreCase = true)

/**
 * The name of a controller class without its `Controller` suffix, or null if it has none.
 */
fun String.controllerBaseName(): String? =
    if (!endsWith("Controller")) {
        null
    } else {
        substring(0, length - "Controller".length)
    }
