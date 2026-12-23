package com.daveme.chocolateCakePHP.view.variable.index

import com.daveme.chocolateCakePHP.cake.ControllerPath
import com.intellij.util.indexing.ID

/**
 * What the variables of one source are indexed under, by the kind of source:
 * - `Movie:index` or `Blog.Movie:index`: an action of a controller, in the app or a plugin
 * - `cell:Inventory:display`: an action of a cell
 * - `element-data:element/Director/filmography`: the data arrays passed to an element
 * - `view-set:Movie/film_director`: the `$this->set()` calls in a view file
 *
 * A view file is given by its template key.
 */
typealias ViewVariablesKey = String

/**
 * The name of a view variable, without its `$`.
 */
typealias ViewVariableName = String

val VIEW_VARIABLE_INDEX_KEY: ID<ViewVariablesKey, ViewVariablesWithRawVars> =
    ID.create("com.daveme.chocolateCakePHP.viewvariableindex.v4")

/**
 * Key under which the `$this->set()` calls of a controller method are indexed.
 */
fun controllerMethodKey(
    controllerPath: ControllerPath,
    methodName: String,
    plugin: String? = null
): ViewVariablesKey {
    val key = if (controllerPath.prefix.isEmpty()) {
        "${controllerPath.name}:${methodName}"
    } else {
        "${controllerPath.prefix}:${controllerPath.name}:${methodName}"
    }
    return if (plugin == null) key else "$plugin.$key"
}

private const val CELL_ACTION_KEY_PREFIX = "cell:"

/**
 * Key under which the `$this->set()` calls of a cell action are indexed.
 */
fun cellActionKey(cellName: String, methodName: String, plugin: String? = null): ViewVariablesKey =
    "${CELL_ACTION_KEY_PREFIX}${plugin?.let { "$it." }.orEmpty()}${cellName}:${methodName}"

private const val ELEMENT_DATA_KEY_PREFIX = "element-data:"

private const val VIEW_SET_KEY_PREFIX = "view-set:"

/**
 * Key under which the data arrays passed to an element (its ViewFileIndex key) are indexed.
 */
fun elementDataKey(viewKey: String): ViewVariablesKey = ELEMENT_DATA_KEY_PREFIX + viewKey

/**
 * Key under which the `$this->set()` calls made inside a view file (its ViewFileIndex key) are
 * indexed.
 */
fun viewSetKey(viewKey: String): ViewVariablesKey = VIEW_SET_KEY_PREFIX + viewKey
