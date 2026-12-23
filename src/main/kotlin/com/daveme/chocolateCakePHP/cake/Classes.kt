package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.configuredmemberindex.MemberKind
import com.daveme.chocolateCakePHP.php.getAllSubclassesRecursively
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.jetbrains.php.lang.psi.resolve.types.PhpType

const val CONTROLLER_PARENT_CLASS = "\\Cake\\Controller\\Controller"

private const val VIEW_HELPER_CAKE_TWO_PARENT_CLASS = "\\AppHelper"
private const val VIEW_HELPER_CAKE_THREE_AND_LATER_PARENT_CLASS = "\\Cake\\View\\Helper"

private const val MODEL_CAKE_TWO_PARENT_CLASS = "\\AppModel"
private const val MODEL_CAKE_THREE_AND_LATER_PARENT_CLASS = "\\Cake\\ORM\\Table"

private const val COMPONENT_CAKE_TWO_PARENT_CLASS = "\\AppComponent"
private const val COMPONENT_CAKE_TWO_BASE_CLASS = "\\Component"
private const val COMPONENT_CAKE_THREE_AND_LATER_PARENT_CLASS = "\\Cake\\Controller\\Component"

private val cakeTwoHelperBlackList = hashSetOf(
    "Html5TestHelper",
    "OtherHelperHelper",
    "OptionEngineHelper",
    "PluggedHelperHelper",
    "HtmlAliasHelper",
    "TestHtmlHelper",
    "TestPluginAppHelper",
    "TimeHelperTestObject",
    "NumberHelperTestObject",
    "TextHelperTestObject"
)

fun PhpIndex.getViewHelperSubclasses(settings: Settings): Collection<PhpClass> {
    val result = mutableSetOf<PhpClass>()
    if (settings.cakeTwoEnabled) {
        result += getAllSubclassesRecursively(VIEW_HELPER_CAKE_TWO_PARENT_CLASS).filter {
            !cakeTwoHelperBlackList.contains(it.name)
        }
    }
    if (settings.cakeThreeOrLaterEnabled) {
        result += getAllSubclassesRecursively(VIEW_HELPER_CAKE_THREE_AND_LATER_PARENT_CLASS)
    }
    return result
}

fun PhpIndex.getModelSubclasses(settings: Settings): Collection<PhpClass> {
    val result = mutableSetOf<PhpClass>()
    if (settings.cakeTwoEnabled) {
        result += getAllSubclassesRecursively(MODEL_CAKE_TWO_PARENT_CLASS)
    }
    if (settings.cakeThreeOrLaterEnabled) {
        result += getAllSubclassesRecursively(MODEL_CAKE_THREE_AND_LATER_PARENT_CLASS)
    }
    return result
}

fun PhpIndex.getComponentSubclasses(settings: Settings): Collection<PhpClass> {
    val result = mutableSetOf<PhpClass>()
    if (settings.cakeTwoEnabled) {
        result += getAllSubclassesRecursively(COMPONENT_CAKE_TWO_PARENT_CLASS)
        // The framework's own components extend Component rather than AppComponent:
        result += getAllSubclassesRecursively(COMPONENT_CAKE_TWO_BASE_CLASS).filter {
            it.fqn != COMPONENT_CAKE_TWO_PARENT_CLASS
        }
    }
    if (settings.cakeThreeOrLaterEnabled) {
        result += getAllSubclassesRecursively(COMPONENT_CAKE_THREE_AND_LATER_PARENT_CLASS)
    }
    return result
}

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

fun PhpIndex.viewHelperClassesFromFieldName(settings: Settings, fieldName: String): Collection<PhpClass> {
    val result = arrayListOf<PhpClass>()
    if (settings.cakeTwoEnabled) {
        result += getClassesByFQN("\\${fieldName}Helper")
    }
    if (settings.cakeThreeOrLaterEnabled) {
        result += getClassesByFQN(
            "\\Cake\\View\\Helper\\${fieldName}Helper"
        )
        result += getClassesByFQN(
            "${settings.appNamespace}\\View\\Helper\\${fieldName}Helper"
        )
        for (pluginConfig in settings.cakeThreeAndLaterPluginConfigs) {
            result += getClassesByFQN("${pluginConfig.namespace}\\View\\Helper\\${fieldName}Helper")
        }
    }
    return result
}

fun PhpIndex.componentAndModelClassesFromFieldName(settings: Settings, fieldName: String): Collection<PhpClass> =
    this.componentFieldClassesFromFieldName(settings, fieldName) +
            this.modelFieldClassesFromFieldName(settings, fieldName)

fun PhpIndex.componentFieldClassesFromFieldName(settings: Settings, fieldName: String): Collection<PhpClass> {
    val result = arrayListOf<PhpClass>()
    if (settings.cakeTwoEnabled) {
        result += getClassesByFQN("\\${fieldName}Component")
    }

    if (settings.cakeThreeOrLaterEnabled) {
        result += getClassesByFQN(
                "\\Cake\\Controller\\Component\\${fieldName}Component"
        )
        result += getClassesByFQN(
                "${settings.appNamespace}\\Controller\\Component\\${fieldName}Component"
        )
        for (pluginConfig in settings.cakeThreeAndLaterPluginConfigs) {
            result += getClassesByFQN("${pluginConfig.namespace}\\Controller\\Component\\${fieldName}Component")
        }
    }
    return result
}

fun PhpIndex.customFinderMethods(types: List<String>, customFinderName: String): Collection<Method> {
    val fullFinderMethodName = "find" + customFinderName
    return types.flatMap { type ->
        getClassesByFQN(type).mapNotNull { phpClass -> phpClass.findMethodByName(fullFinderMethodName) }
    }
}

fun PhpIndex.modelFieldClassesFromFieldName(settings: Settings, fieldName: String): Collection<PhpClass> {
    val result = arrayListOf<PhpClass>()
    if (settings.cakeTwoEnabled) {
        result += getClassesByFQN("\\$fieldName")
    }
    if (settings.cakeThreeOrLaterEnabled) {
        result += getClassesByFQN(
                "${settings.appNamespace}\\Model\\Table\\$fieldName"
        )
        for (pluginConfig in settings.cakeThreeAndLaterPluginConfigs) {
            result += getClassesByFQN("${pluginConfig.namespace}\\Model\\Table\\${fieldName}")
        }
    }
    return result
}

fun viewHelperTypeFromFieldName(settings: Settings, fieldName: String): PhpType {
    var result = PhpType()
    if (settings.cakeTwoEnabled) {
        result = result.add("\\${fieldName}Helper")
    }
    if (settings.cakeThreeOrLaterEnabled) {
        result = result.add("\\Cake\\View\\Helper\\${fieldName}Helper")
            .add("${settings.appNamespace}\\View\\Helper\\${fieldName}Helper")
        for (pluginConfig in settings.cakeThreeAndLaterPluginConfigs) {
            result = result.add("${pluginConfig.namespace}\\View\\Helper\\${fieldName}Helper")
        }
    }
    return result
}

/**
 * The type a controller field has by convention, leaving out [excludedKinds]. Only CakePHP 2
 * configuration rules kinds out, and its classes are global.
 */
fun controllerConventionType(settings: Settings, fieldName: String, excludedKinds: Set<MemberKind>): PhpType {
    if (excludedKinds.isEmpty()) {
        return componentOrModelTypeFromFieldName(settings, fieldName)
    }
    val result = PhpType()
    if (MemberKind.COMPONENT !in excludedKinds) {
        result.add("\\${fieldName}Component")
    }
    if (MemberKind.TABLE !in excludedKinds) {
        result.add("\\$fieldName")
    }
    return result
}

fun componentOrModelTypeFromFieldName(settings: Settings, fieldName: String): PhpType {
    var result = PhpType()
    if (settings.cakeTwoEnabled) {
       result = result .add("\\" + fieldName)
            .add("\\" + fieldName + "Component")
    }
    if (settings.cakeThreeOrLaterEnabled) {
        // todo defer lookup to `complete()` in typeProviders and only use either
        //      the singular or plural, whichever is available.
        val pluralFieldName = Inflector.pluralize(fieldName)

        result = result.add("\\Cake\\Controller\\Component\\${fieldName}Component")
            .add("${settings.appNamespace}\\Controller\\Component\\${fieldName}Component")
            .add("${settings.appNamespace}\\Model\\Table\\${pluralFieldName}Table")
            .add("${settings.appNamespace}\\Model\\Table\\${fieldName}Table")
        for (pluginConfig in settings.cakeThreeAndLaterPluginConfigs) {
            result = result.add("${pluginConfig.namespace}\\Controller\\Component\\${fieldName}Component")
        }
    }
    return result
}

fun controllerTypeFromControllerName(settings: Settings, controllerName: String): PhpType {
    var result = PhpType()
    if (settings.cakeTwoEnabled) {
        result = result.add("\\${controllerName}Controller")
    }
    if (settings.cakeThreeOrLaterEnabled) {
        result = result.add("\\Cake\\Controller\\${controllerName}Controller")
            .add("${settings.appNamespace}\\Controller\\${controllerName}Controller")
        for (pluginConfig in settings.cakeThreeAndLaterPluginConfigs) {
            result = result.add("${pluginConfig.namespace}\\Controller\\${controllerName}Controller")
        }
    }
    return result
}

fun viewType(settings: Settings): PhpType {
    var result = PhpType()
    if (settings.cakeTwoEnabled) {
        result = result.add("\\AppView")
    }
    if (settings.cakeThreeOrLaterEnabled) {
        result = result.add("${settings.appNamespace}\\View\\AppView")
    }
    return result
}
