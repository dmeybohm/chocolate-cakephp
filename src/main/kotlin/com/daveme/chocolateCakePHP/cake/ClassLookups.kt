package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.php.getAllSubclassesRecursively
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.jetbrains.php.lang.psi.resolve.types.PhpType

const val CONTROLLER_PARENT_CLASS = "\\Cake\\Controller\\Controller"

fun PhpIndex.getViewHelperSubclasses(settings: Settings): Collection<PhpClass> =
    settings.classConventions.flatMapTo(mutableSetOf()) { it.helperSubclasses(this) }

fun PhpIndex.getModelSubclasses(settings: Settings): Collection<PhpClass> =
    settings.classConventions.flatMapTo(mutableSetOf()) { it.modelSubclasses(this) }

fun PhpIndex.getComponentSubclasses(settings: Settings): Collection<PhpClass> =
    settings.classConventions.flatMapTo(mutableSetOf()) { it.componentSubclasses(this) }

fun PhpIndex.getCellSubclasses(settings: Settings): Collection<PhpClass> {
    if (!settings.cakeThreeOrLaterEnabled) {
        return emptyList()
    }
    return getAllSubclassesRecursively(CELL_PARENT_CLASS)
}

/**
 * The controllers a route target can name: the concrete subclasses of the CakePHP 3+ base
 * controller, leaving out the framework's own, `AppController` and classes not named as
 * controllers.
 */
fun PhpIndex.getControllerSubclasses(settings: Settings): Collection<PhpClass> {
    if (!settings.cakeThreeOrLaterEnabled) {
        return emptyList()
    }
    return getAllSubclassesRecursively(CONTROLLER_PARENT_CLASS).filter {
        !it.isAbstract && it.name != "AppController" && it.name.endsWith("Controller") &&
            !it.fqn.startsWith("\\Cake\\", ignoreCase = true)
    }
}

/**
 * The helper classes the field [fieldName] of a view can hold.
 */
fun PhpIndex.viewHelperClassesFromFieldName(settings: Settings, fieldName: String): Collection<PhpClass> =
    settings.classConventions.flatMap { it.helperFqns(settings, fieldName) }.flatMap { getClassesByFQN(it) }

/**
 * The component classes the field [fieldName] of a controller can hold.
 */
fun PhpIndex.componentFieldClassesFromFieldName(settings: Settings, fieldName: String): Collection<PhpClass> =
    settings.classConventions.flatMap { it.componentFqns(settings, fieldName) }.flatMap { getClassesByFQN(it) }

/**
 * The finder methods the name [customFinderName] stands for in the classes [types], such as
 * `findRecent()` for `Recent`.
 */
fun PhpIndex.customFinderMethods(types: List<String>, customFinderName: String): Collection<Method> {
    val fullFinderMethodName = "find" + customFinderName
    return types.flatMap { type ->
        getClassesByFQN(type).mapNotNull { phpClass -> phpClass.findMethodByName(fullFinderMethodName) }
    }
}

/**
 * The model and table classes whose short name is [fieldName].
 */
fun PhpIndex.modelFieldClassesFromFieldName(settings: Settings, fieldName: String): Collection<PhpClass> =
    settings.classConventions.flatMap { it.modelFqns(settings, fieldName) }.flatMap { getClassesByFQN(it) }

/**
 * The type of the field [fieldName] of a view: every helper class it can hold, whether or not the
 * class exists.
 */
fun viewHelperTypeFromFieldName(settings: Settings, fieldName: String): PhpType =
    typeOf(settings.classConventions.flatMap { it.helperFqns(settings, fieldName) })

/**
 * The type of the field [fieldName] of a controller: every component, model or table class it can
 * hold, whether or not the class exists.
 */
fun componentOrModelTypeFromFieldName(settings: Settings, fieldName: String): PhpType =
    typeOf(settings.classConventions.flatMap { it.controllerFieldFqns(settings, fieldName) })

/**
 * The type of `$this` in a view file: the app's view class in each enabled version.
 */
fun viewType(settings: Settings): PhpType =
    typeOf(settings.classConventions.map { it.viewFqn(settings) })

private fun typeOf(fqns: List<String>): PhpType =
    PhpType().apply { fqns.forEach { add(it) } }
