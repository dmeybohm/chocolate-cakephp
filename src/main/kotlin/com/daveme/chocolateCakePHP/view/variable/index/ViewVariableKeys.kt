package com.daveme.chocolateCakePHP.view.variable.index

import com.daveme.chocolateCakePHP.cake.ControllerPath
import com.intellij.util.indexing.ID

// One of three key kinds, see controllerMethodKey(), elementDataKey() and viewSetKey():
//   Movie:index, Blog.Movie:index                vars set by a controller action, of the app or a plugin
//   element-data:element/Director/filmography    data arrays passed to that element by $this->element() calls
//   view-set:Movie/film_director                 $this->set() calls made inside that view file
// The view path part is the ViewFileIndex canonical key (relative to the templates dir, no extension).
typealias ViewVariablesKey = String

// The name of the variable
typealias ViewVariableName = String

val VIEW_VARIABLE_INDEX_KEY: ID<ViewVariablesKey, ViewVariablesWithRawVars> =
    ID.create("com.daveme.chocolateCakePHP.viewvariableindex.v4")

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
