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

fun PhpIndex.viewHelperClassesFromFieldName(settings: Settings, fieldName: String): Collection<PhpClass> =
    settings.classConventions.flatMap { it.helperFqns(settings, fieldName) }.flatMap { getClassesByFQN(it) }

fun PhpIndex.componentAndModelClassesFromFieldName(settings: Settings, fieldName: String): Collection<PhpClass> =
    this.componentFieldClassesFromFieldName(settings, fieldName) +
            this.modelFieldClassesFromFieldName(settings, fieldName)

fun PhpIndex.componentFieldClassesFromFieldName(settings: Settings, fieldName: String): Collection<PhpClass> =
    settings.classConventions.flatMap { it.componentFqns(settings, fieldName) }.flatMap { getClassesByFQN(it) }

fun PhpIndex.customFinderMethods(types: List<String>, customFinderName: String): Collection<Method> {
    val fullFinderMethodName = "find" + customFinderName
    return types.flatMap { type ->
        getClassesByFQN(type).mapNotNull { phpClass -> phpClass.findMethodByName(fullFinderMethodName) }
    }
}

fun PhpIndex.modelFieldClassesFromFieldName(settings: Settings, fieldName: String): Collection<PhpClass> =
    settings.classConventions.flatMap { it.modelFqns(settings, fieldName) }.flatMap { getClassesByFQN(it) }

fun viewHelperTypeFromFieldName(settings: Settings, fieldName: String): PhpType =
    typeOf(settings.classConventions.flatMap { it.helperFqns(settings, fieldName) })

fun componentOrModelTypeFromFieldName(settings: Settings, fieldName: String): PhpType =
    typeOf(settings.classConventions.flatMap { it.controllerFieldFqns(settings, fieldName) })

fun controllerTypeFromControllerName(settings: Settings, controllerName: String): PhpType =
    typeOf(settings.classConventions.flatMap { it.controllerFqns(settings, controllerName) })

fun viewType(settings: Settings): PhpType =
    typeOf(settings.classConventions.map { it.viewFqn(settings) })

private fun typeOf(fqns: List<String>): PhpType =
    PhpType().apply { fqns.forEach { add(it) } }
