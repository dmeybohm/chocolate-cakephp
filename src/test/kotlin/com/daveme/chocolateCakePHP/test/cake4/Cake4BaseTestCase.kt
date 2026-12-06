package com.daveme.chocolateCakePHP.test.cake4

import com.daveme.chocolateCakePHP.CakeThreePluginConfig
import com.daveme.chocolateCakePHP.test.BaseTestCase

abstract class Cake4BaseTestCase : BaseTestCase() {

    override val cakeMajorVersion = 4
    override val controllerDirectory = "cake4/src4/Controller"
    override val templatesDirectory = "cake4/templates"
    override val controllerNamespace: String? = "App\\Controller"
    override val sourceDirectory = "cake4/src4"
    override val appNamespace: String? = "App"
    override val routesPath = "cake4/config/routes.php"

    override fun setUp() {
        super.setUp()

        resetSettings {
            cake3ForceEnabled = true
            cake2ForceEnabled = false
            appDirectory = "src4"
            pluginConfigs = listOf(CakeThreePluginConfig(
                pluginName = "TestPlugin",
                namespace = "\\TestPlugin",
                pluginPath = "vendor/test/test_plugin"
            ))
            composerJsonPath = "cake4/composer.json"
        }
        myFixture.copyFileToProject("cake4/composer.json")

        setUpTestFiles()
    }

    abstract fun setUpTestFiles()

}
