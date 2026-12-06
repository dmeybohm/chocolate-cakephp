package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.CakeThreePluginConfig
import com.daveme.chocolateCakePHP.test.BaseTestCase

abstract class Cake3BaseTestCase : BaseTestCase() {

    override val cakeMajorVersion = 3
    override val controllerDirectory = "cake3/src/Controller"
    override val templatesDirectory = "cake3/src/Template"
    override val controllerNamespace: String? = "App\\Controller"
    override val templateExtension = "ctp"
    override val sourceDirectory = "cake3/src"
    override val appNamespace: String? = "App"
    override val routesPath = "cake3/config/routes.php"

    override fun setUp() {
        super.setUp()

        resetSettings {
            cake3ForceEnabled = true
            cake2ForceEnabled = false
            appDirectory = "src"
            pluginConfigs = listOf(CakeThreePluginConfig(
                pluginName = "TestPlugin",
                namespace = "\\TestPlugin",
                pluginPath = "vendor/test/test_plugin"
            ))
            composerJsonPath = "cake3/composer.json"
        }
        myFixture.copyFileToProject("cake3/composer.json")

        setUpTestFiles()
    }

    abstract fun setUpTestFiles()

}