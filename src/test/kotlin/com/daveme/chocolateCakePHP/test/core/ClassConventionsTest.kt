package com.daveme.chocolateCakePHP.test.core

import com.daveme.chocolateCakePHP.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.componentFieldClassesFromFieldName
import com.daveme.chocolateCakePHP.cake.componentOrModelTypeFromFieldName
import com.daveme.chocolateCakePHP.cake.controllerTypeFromControllerName
import com.daveme.chocolateCakePHP.cake.getComponentSubclasses
import com.daveme.chocolateCakePHP.cake.getModelSubclasses
import com.daveme.chocolateCakePHP.cake.getViewHelperSubclasses
import com.daveme.chocolateCakePHP.cake.modelFieldClassesFromFieldName
import com.daveme.chocolateCakePHP.cake.viewHelperClassesFromFieldName
import com.daveme.chocolateCakePHP.cake.viewHelperTypeFromFieldName
import com.daveme.chocolateCakePHP.cake.viewType
import com.daveme.chocolateCakePHP.test.BaseTestCase
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.jetbrains.php.lang.psi.resolve.types.PhpType

class ClassConventionsTest : BaseTestCase() {

    private val settings get() = Settings.getInstance(project)
    private val phpIndex get() = PhpIndex.getInstance(project)

    private fun enable(cakeTwo: Boolean, cakeThreeOrLater: Boolean) = resetSettings {
        autoDetect = false
        cakeTwoForceEnabled = cakeTwo
        cakeThreeOrLaterForceEnabled = cakeThreeOrLater
        appNamespace = "\\App"
        pluginConfigs = listOf(CakeThreeAndLaterPluginConfig(namespace = "\\Blog", pluginPath = "plugins/Blog"))
    }

    private fun assertTypes(type: PhpType, vararg expected: String) =
        assertEquals(expected.toSet(), type.types)

    private fun assertClasses(classes: Collection<PhpClass>, vararg expected: String) =
        assertEquals(expected.toList(), classes.map { it.fqn })

    private fun writeClasses() {
        writeFile("classes/global.php", """
            <?php
            class Component {}
            class AppComponent extends Component {}
            class AppHelper {}
            class AppModel {}
            class LampComponent extends AppComponent {}
            class CoreComponent extends Component {}
            class LampHelper extends AppHelper {}
            class OtherHelperHelper extends AppHelper {}
            class Lamp extends AppModel {}
        """.trimIndent())
        for ((namespace, name, parent) in listOf(
            Triple("Cake\\Controller", "Component", null),
            Triple("Cake\\Controller\\Component", "LampComponent", "\\Cake\\Controller\\Component"),
            Triple("App\\Controller\\Component", "LampComponent", "\\Cake\\Controller\\Component"),
            Triple("Blog\\Controller\\Component", "LampComponent", "\\Cake\\Controller\\Component"),
            Triple("Cake\\View", "Helper", null),
            Triple("Cake\\View\\Helper", "LampHelper", "\\Cake\\View\\Helper"),
            Triple("App\\View\\Helper", "LampHelper", "\\Cake\\View\\Helper"),
            Triple("Blog\\View\\Helper", "LampHelper", "\\Cake\\View\\Helper"),
            Triple("Cake\\ORM", "Table", null),
            Triple("App\\Model\\Table", "Lamp", "\\Cake\\ORM\\Table"),
            Triple("Blog\\Model\\Table", "Lamp", "\\Cake\\ORM\\Table"),
        )) {
            val extends = parent?.let { " extends $it" }.orEmpty()
            writeFile(
                "classes/${namespace.replace('\\', '/')}/$name.php",
                "<?php\nnamespace $namespace;\nclass $name$extends {}\n"
            )
        }
    }

    fun `test types with only CakePHP 2 enabled`() {
        enable(cakeTwo = true, cakeThreeOrLater = false)

        assertTypes(viewHelperTypeFromFieldName(settings, "Lamp"), "\\LampHelper")
        assertTypes(componentOrModelTypeFromFieldName(settings, "Lamp"), "\\Lamp", "\\LampComponent")
        assertTypes(controllerTypeFromControllerName(settings, "Lamp"), "\\LampController")
        assertTypes(viewType(settings), "\\AppView")
    }

    fun `test types with only CakePHP 3 or later enabled`() {
        enable(cakeTwo = false, cakeThreeOrLater = true)

        assertTypes(
            viewHelperTypeFromFieldName(settings, "Lamp"),
            "\\Cake\\View\\Helper\\LampHelper", "\\App\\View\\Helper\\LampHelper", "\\Blog\\View\\Helper\\LampHelper",
        )
        assertTypes(
            componentOrModelTypeFromFieldName(settings, "Lamp"),
            "\\Cake\\Controller\\Component\\LampComponent",
            "\\App\\Controller\\Component\\LampComponent",
            "\\App\\Model\\Table\\LampsTable",
            "\\App\\Model\\Table\\LampTable",
            "\\Blog\\Controller\\Component\\LampComponent",
        )
        assertTypes(
            controllerTypeFromControllerName(settings, "Lamp"),
            "\\Cake\\Controller\\LampController", "\\App\\Controller\\LampController", "\\Blog\\Controller\\LampController",
        )
        assertTypes(viewType(settings), "\\App\\View\\AppView")
    }

    fun `test types with both versions enabled`() {
        enable(cakeTwo = true, cakeThreeOrLater = true)

        assertTypes(viewType(settings), "\\AppView", "\\App\\View\\AppView")
        assertTypes(
            viewHelperTypeFromFieldName(settings, "Lamp"),
            "\\LampHelper",
            "\\Cake\\View\\Helper\\LampHelper", "\\App\\View\\Helper\\LampHelper", "\\Blog\\View\\Helper\\LampHelper",
        )
    }

    fun `test nothing is found with no version enabled`() {
        writeClasses()
        enable(cakeTwo = false, cakeThreeOrLater = false)

        assertTypes(viewType(settings))
        assertTypes(componentOrModelTypeFromFieldName(settings, "Lamp"))
        assertClasses(phpIndex.viewHelperClassesFromFieldName(settings, "Lamp"))
        assertClasses(phpIndex.getComponentSubclasses(settings))
    }

    fun `test classes by name with both versions enabled`() {
        writeClasses()
        enable(cakeTwo = true, cakeThreeOrLater = true)

        assertClasses(
            phpIndex.viewHelperClassesFromFieldName(settings, "Lamp"),
            "\\LampHelper",
            "\\Cake\\View\\Helper\\LampHelper", "\\App\\View\\Helper\\LampHelper", "\\Blog\\View\\Helper\\LampHelper",
        )
        assertClasses(
            phpIndex.componentFieldClassesFromFieldName(settings, "Lamp"),
            "\\LampComponent",
            "\\Cake\\Controller\\Component\\LampComponent",
            "\\App\\Controller\\Component\\LampComponent",
            "\\Blog\\Controller\\Component\\LampComponent",
        )
        assertClasses(
            phpIndex.modelFieldClassesFromFieldName(settings, "Lamp"),
            "\\Lamp", "\\App\\Model\\Table\\Lamp", "\\Blog\\Model\\Table\\Lamp",
        )
    }

    fun `test subclasses of the CakePHP 2 base classes`() {
        writeClasses()
        enable(cakeTwo = true, cakeThreeOrLater = false)

        assertClasses(phpIndex.getViewHelperSubclasses(settings), "\\LampHelper")
        assertClasses(phpIndex.getModelSubclasses(settings), "\\Lamp")
        val components = phpIndex.getComponentSubclasses(settings).map { it.fqn }
        assertEquals("\\LampComponent", components.first())
        assertSameElements(components, "\\LampComponent", "\\CoreComponent")
    }

    fun `test subclasses with both versions enabled`() {
        writeClasses()
        enable(cakeTwo = true, cakeThreeOrLater = true)

        val helpers = phpIndex.getViewHelperSubclasses(settings).map { it.fqn }
        assertEquals("\\LampHelper", helpers.first())
        assertSameElements(
            helpers,
            "\\LampHelper",
            "\\Cake\\View\\Helper\\LampHelper", "\\App\\View\\Helper\\LampHelper", "\\Blog\\View\\Helper\\LampHelper",
        )
        assertSameElements(
            phpIndex.getModelSubclasses(settings).map { it.fqn },
            "\\Lamp", "\\App\\Model\\Table\\Lamp", "\\Blog\\Model\\Table\\Lamp",
        )
    }
}
