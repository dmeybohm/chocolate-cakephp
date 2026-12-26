package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.allSubclassesRecursively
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
     * The app's view class.
     */
    abstract fun viewFqn(settings: Settings): String

    abstract fun helperSubclasses(phpIndex: PhpIndex): Collection<PhpClass>

    abstract fun modelSubclasses(phpIndex: PhpIndex): Collection<PhpClass>

    abstract fun componentSubclasses(phpIndex: PhpIndex): Collection<PhpClass>
}

/**
 * The class conventions of the enabled versions.
 */
internal val Settings.classConventions: List<ClassConventions>
    get() = listOfNotNull(
        CakeTwoClassConventions.takeIf { cakeTwoEnabled },
        CakeThreeOrLaterClassConventions.takeIf { cakeThreeOrLaterEnabled },
    )

internal object CakeTwoClassConventions : ClassConventions() {

    private const val APP_HELPER_CLASS = "\\AppHelper"
    private const val APP_MODEL_CLASS = "\\AppModel"
    private const val APP_COMPONENT_CLASS = "\\AppComponent"
    private const val COMPONENT_BASE_CLASS = "\\Component"

    // The helpers of CakePHP 2's own tests:
    private val testHelperNames = hashSetOf(
        "Html5TestHelper",
        "OtherHelperHelper",
        "OptionEngineHelper",
        "PluggedHelperHelper",
        "HtmlAliasHelper",
        "TestHtmlHelper",
        "TestPluginAppHelper",
        "TimeHelperTestObject",
        "NumberHelperTestObject",
        "TextHelperTestObject",
    )

    override fun helperFqns(settings: Settings, name: String) = listOf("\\${name}Helper")

    override fun componentFqns(settings: Settings, name: String) = listOf("\\${name}Component")

    override fun modelFqns(settings: Settings, name: String) = listOf("\\$name")

    override fun controllerFieldFqns(settings: Settings, name: String) =
        modelFqns(settings, name) + componentFqns(settings, name)

    override fun viewFqn(settings: Settings) = "\\AppView"

    override fun helperSubclasses(phpIndex: PhpIndex) =
        phpIndex.allSubclassesRecursively(APP_HELPER_CLASS).filter { it.name !in testHelperNames }

    override fun modelSubclasses(phpIndex: PhpIndex) =
        phpIndex.allSubclassesRecursively(APP_MODEL_CLASS)

    // The framework's own components extend Component rather than AppComponent:
    override fun componentSubclasses(phpIndex: PhpIndex) =
        phpIndex.allSubclassesRecursively(APP_COMPONENT_CLASS) +
            phpIndex.allSubclassesRecursively(COMPONENT_BASE_CLASS).filter { it.fqn != APP_COMPONENT_CLASS }
}

private object CakeThreeOrLaterClassConventions : ClassConventions() {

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

    override fun viewFqn(settings: Settings) = "${settings.appNamespace}\\View\\AppView"

    override fun helperSubclasses(phpIndex: PhpIndex) =
        phpIndex.allSubclassesRecursively(HELPER_PARENT_CLASS)

    override fun modelSubclasses(phpIndex: PhpIndex) =
        phpIndex.allSubclassesRecursively(TABLE_PARENT_CLASS)

    override fun componentSubclasses(phpIndex: PhpIndex) =
        phpIndex.allSubclassesRecursively(COMPONENT_PARENT_CLASS)

    private fun inFrameworkAppAndPlugins(settings: Settings, relativeName: String) =
        listOf("\\Cake\\$relativeName") + inAppAndPlugins(settings, relativeName)

    private fun inAppAndPlugins(settings: Settings, relativeName: String) =
        listOf("${settings.appNamespace}\\$relativeName") +
            settings.cakeThreeOrLaterPluginConfigs.map { "${it.namespace}\\$relativeName" }
}
