package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.php.getAllSubclassesRecursively
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.PhpClass

/**
 * The names a CakePHP version gives its classes, and the base classes they extend.
 */
internal sealed class ClassConventions {

    /**
     * The classes the helper [name] can be.
     */
    abstract fun helperFqns(settings: Settings, name: String): List<String>

    /**
     * The classes the component [name] can be.
     */
    abstract fun componentFqns(settings: Settings, name: String): List<String>

    /**
     * The model or table classes whose short name is [name].
     */
    abstract fun modelFqns(settings: Settings, name: String): List<String>

    /**
     * The classes a controller's field [name] can hold: a component, a model or a table.
     */
    abstract fun controllerFieldFqns(settings: Settings, name: String): List<String>

    /**
     * The classes the controller [name] can be.
     */
    abstract fun controllerFqns(settings: Settings, name: String): List<String>

    /**
     * The app's view class.
     */
    abstract fun viewFqn(settings: Settings): String

    abstract fun helperSubclasses(phpIndex: PhpIndex): Collection<PhpClass>

    abstract fun modelSubclasses(phpIndex: PhpIndex): Collection<PhpClass>

    abstract fun componentSubclasses(phpIndex: PhpIndex): Collection<PhpClass>
}

internal object CakeTwoClassConventions : ClassConventions() {

    private const val HELPER_PARENT_CLASS = "\\AppHelper"
    private const val MODEL_PARENT_CLASS = "\\AppModel"
    private const val COMPONENT_PARENT_CLASS = "\\AppComponent"
    private const val COMPONENT_BASE_CLASS = "\\Component"

    private val helperBlackList = hashSetOf(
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

    override fun helperFqns(settings: Settings, name: String) = listOf("\\${name}Helper")

    override fun componentFqns(settings: Settings, name: String) = listOf("\\${name}Component")

    override fun modelFqns(settings: Settings, name: String) = listOf("\\$name")

    override fun controllerFieldFqns(settings: Settings, name: String) =
        modelFqns(settings, name) + componentFqns(settings, name)

    override fun controllerFqns(settings: Settings, name: String) = listOf("\\${name}Controller")

    override fun viewFqn(settings: Settings) = "\\AppView"

    override fun helperSubclasses(phpIndex: PhpIndex) =
        phpIndex.getAllSubclassesRecursively(HELPER_PARENT_CLASS).filter { it.name !in helperBlackList }

    override fun modelSubclasses(phpIndex: PhpIndex) =
        phpIndex.getAllSubclassesRecursively(MODEL_PARENT_CLASS)

    // The framework's own components extend Component rather than AppComponent:
    override fun componentSubclasses(phpIndex: PhpIndex) =
        phpIndex.getAllSubclassesRecursively(COMPONENT_PARENT_CLASS) +
            phpIndex.getAllSubclassesRecursively(COMPONENT_BASE_CLASS).filter { it.fqn != COMPONENT_PARENT_CLASS }
}

internal object CakeThreeAndLaterClassConventions : ClassConventions() {

    private const val HELPER_PARENT_CLASS = "\\Cake\\View\\Helper"
    private const val TABLE_PARENT_CLASS = "\\Cake\\ORM\\Table"
    private const val COMPONENT_PARENT_CLASS = "\\Cake\\Controller\\Component"

    override fun helperFqns(settings: Settings, name: String) =
        inFrameworkAppAndPlugins(settings, "View\\Helper\\${name}Helper")

    override fun componentFqns(settings: Settings, name: String) =
        inFrameworkAppAndPlugins(settings, "Controller\\Component\\${name}Component")

    override fun modelFqns(settings: Settings, name: String) =
        inAppAndPlugins(settings, "Model\\Table\\$name")

    // todo defer lookup to `complete()` in typeProviders and only use either
    //      the singular or plural, whichever is available.
    override fun controllerFieldFqns(settings: Settings, name: String) =
        componentFqns(settings, name) + listOf(
            "${settings.appNamespace}\\Model\\Table\\${Inflector.pluralize(name)}Table",
            "${settings.appNamespace}\\Model\\Table\\${name}Table",
        )

    override fun controllerFqns(settings: Settings, name: String) =
        inFrameworkAppAndPlugins(settings, "Controller\\${name}Controller")

    override fun viewFqn(settings: Settings) = "${settings.appNamespace}\\View\\AppView"

    override fun helperSubclasses(phpIndex: PhpIndex) =
        phpIndex.getAllSubclassesRecursively(HELPER_PARENT_CLASS)

    override fun modelSubclasses(phpIndex: PhpIndex) =
        phpIndex.getAllSubclassesRecursively(TABLE_PARENT_CLASS)

    override fun componentSubclasses(phpIndex: PhpIndex) =
        phpIndex.getAllSubclassesRecursively(COMPONENT_PARENT_CLASS)

    private fun inFrameworkAppAndPlugins(settings: Settings, relativeName: String) =
        listOf("\\Cake\\$relativeName") + inAppAndPlugins(settings, relativeName)

    private fun inAppAndPlugins(settings: Settings, relativeName: String) =
        listOf("${settings.appNamespace}\\$relativeName") +
            settings.cakeThreeAndLaterPluginConfigs.map { "${it.namespace}\\$relativeName" }
}
