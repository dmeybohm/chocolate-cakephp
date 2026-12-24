package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.core.Settings
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiFile
import com.jetbrains.php.lang.psi.elements.Method

/**
 * A kind of class whose public methods can be actions that render a template.
 */
enum class ActionOwnerKind {
    CakeTwoController,
    Controller,
    Cell,
}

// The method names of CakePHP 3, 4, 5 and 6's Controller, public or not, pinned by the
// testFrameworkControllerPublicMethodNames and testFrameworkControllerNonPublicMethodNames
// assumption tests. The file indexes use this list, and an index can't depend on the
// project's CakePHP version, so it holds every version's names. A name that only some
// versions have, such as loadModel or templatePath, is not an action on any of them:
private val controllerMethodNames: Set<String> = listOf(
    "__construct", "__get", "__set", "_loadComponents", "_mergeControllerVars", "_mergeProperty",
    "_mergePropertyData", "_mergeVars", "_setModelClass", "_templatePath", "_viewPath",
    "addViewClasses", "afterFilter", "beforeFilter", "beforeRedirect", "beforeRender",
    "chooseViewClass", "components", "createView", "disableAutoRender", "dispatchEvent",
    "enableAutoRender", "eventManager", "fetchModel", "fetchTable", "getAction",
    "getEventManager", "getMiddleware", "getModelType", "getName", "getPlugin", "getRequest",
    "getResponse", "getTableLocator", "implementedEvents", "initialize", "invokeAction",
    "isAction", "isAutoRenderEnabled", "loadComponent", "loadModel", "log", "middleware",
    "modelFactory", "modelType", "paginate", "redirect", "referer", "render", "requestAction",
    "set", "setAction", "setEventManager", "setModelType", "setName", "setPlugin", "setRequest",
    "setResponse", "setTableLocator", "shutdownProcess", "startupProcess", "tableLocator",
    "templatePath", "viewBuilder", "viewClasses", "viewOptions",
).map { it.lowercase() }.toHashSet()

// The public method names of CakePHP 2's Controller, pinned by testFrameworkControllerPublicMethodNames.
// Those that are not public all start with an underscore:
private val cakeTwoControllerMethodNames: Set<String> = listOf(
    "__construct", "__get", "__isset", "__set", "afterFilter", "afterScaffoldSave",
    "afterScaffoldSaveError", "beforeFilter", "beforeRedirect", "beforeRender",
    "beforeScaffold", "constructClasses", "disableCache", "dispatchMethod", "flash",
    "getEventManager", "header", "httpCodes", "implementedEvents", "invokeAction",
    "loadModel", "log", "paginate", "postConditions", "redirect", "referer", "render",
    "requestAction", "scaffoldError", "set", "setAction", "setRequest", "shutdownProcess",
    "startupProcess", "toString", "validate", "validateErrors",
).map { it.lowercase() }.toHashSet()

// The public method names of CakePHP 3, 4 and 5's Cell, pinned by testFrameworkCellPublicMethodNames:
private val cellMethodNames: Set<String> = listOf(
    "__construct", "__debugInfo", "__get", "__set", "__toString", "createView",
    "dispatchEvent", "eventManager", "fetchModel", "fetchTable", "getEventManager",
    "getModelType", "getTableLocator", "initialize", "loadModel", "modelFactory", "modelType",
    "render", "set", "setEventManager", "setModelType", "setTableLocator", "tableLocator",
    "viewBuilder", "viewOptions",
).map { it.lowercase() }.toHashSet()

/**
 * Whether a public method with this name, in a class of this kind, is an action.
 */
fun isActionName(name: String, kind: ActionOwnerKind): Boolean {
    val lowerName = name.lowercase()
    return when (kind) {
        ActionOwnerKind.CakeTwoController ->
            !lowerName.startsWith("_") && lowerName !in cakeTwoControllerMethodNames
        ActionOwnerKind.Controller ->
            lowerName !in controllerMethodNames
        ActionOwnerKind.Cell ->
            lowerName !in cellMethodNames
    }
}

/**
 * Whether a method is an action of its controller or cell.
 */
fun isActionMethod(method: Method, kind: ActionOwnerKind): Boolean =
    method.access.isPublic && isActionName(method.name, kind)

fun isCakeControllerFile(file: VirtualFile): Boolean {
    return file.nameWithoutExtension.endsWith("Controller")
}

fun isCakeControllerFile(file: PsiFile): Boolean {
    val virtualFile = file.virtualFile ?: return false
    return isCakeControllerFile(virtualFile)
}

/**
 * Whether a controller file belongs to a CakePHP 2 app or plugin.
 */
fun isCakeTwoControllerFile(settings: Settings, file: VirtualFile): Boolean =
    // A plugin controller is not under the app directory, so with only CakePHP 2
    // enabled every controller is a CakePHP 2 one:
    settings.cakeTwoEnabled && (!settings.cakeThreeOrLaterEnabled || isCakeTwoController(file, settings))

/**
 * The kind of action owner a file holds, or null when it is neither a controller nor a cell.
 */
fun actionOwnerKindOf(settings: Settings, file: VirtualFile): ActionOwnerKind? =
    when {
        isCakeControllerFile(file) ->
            if (isCakeTwoControllerFile(settings, file)) {
                ActionOwnerKind.CakeTwoController
            } else {
                ActionOwnerKind.Controller
            }
        settings.cakeThreeOrLaterEnabled && isCakeCellFile(file) -> ActionOwnerKind.Cell
        else -> null
    }

internal fun isCakeTwoController(
    controllerFile: VirtualFile,
    settings: Settings
): Boolean {
    var controllerDir: VirtualFile? = controllerFile.parent
    while (controllerDir != null && controllerDir.name != "Controller") {
        controllerDir = controllerDir.parent
    }
    if (controllerDir == null) {
        return false
    }
    val topSourceDir = controllerDir.parent ?: return false
    if (isCakeTwoPluginDirectory(topSourceDir, settings)) {
        return true
    }
    if (!matchesCakeTwoAppDirectory(topSourceDir, settings)) {
        return false
    }
    // Both settings match by trailing components, so when one nests the other the longer one names the directory:
    return !matchesAppDirectory(topSourceDir, settings) ||
        pathComponentCount(settings.cakeTwoAppDirectory) > pathComponentCount(settings.appDirectory)
}

private fun pathComponentCount(path: String): Int = path.split("/").size

// CakePHP 3+ plugins have `src` between the plugin and its `Controller` directory, so they don't match:
private fun isCakeTwoPluginDirectory(directory: VirtualFile, settings: Settings): Boolean {
    val pluginsDir = directory.parent
    if (pluginsDir != null && pluginsDir.name in cakeTwoPluginDirectoryNames &&
        pluginsDir.parent?.let { matchesCakeTwoAppDirectory(it, settings) } == true) {
        return true
    }
    return configuredCakeTwoPluginOfDirectory(directory, settings) != null
}
