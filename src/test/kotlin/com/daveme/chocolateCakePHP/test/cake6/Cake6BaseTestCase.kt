package com.daveme.chocolateCakePHP.test.cake6

import com.daveme.chocolateCakePHP.CakeThreePluginConfig
import com.daveme.chocolateCakePHP.test.BaseTestCase

abstract class Cake6BaseTestCase : BaseTestCase()  {

    override val cakeMajorVersion = 6
    override val controllerDirectory = "cake6/src6/Controller"
    override val templatesDirectory = "cake6/templates"
    override val controllerNamespace: String? = "App\\Controller"
    override val sourceDirectory = "cake6/src6"
    override val appNamespace: String? = "App"
    override val routesPath = "cake6/config/routes.php"

    override fun setUp() {
        super.setUp()

        resetSettings {
            cake3ForceEnabled = true
            cake2ForceEnabled = false
            appDirectory = "src6"
            pluginConfigs = listOf(CakeThreePluginConfig(
                namespace = "\\TestPlugin",
                pluginPath = "vendor/test/test_plugin"
            ))
            composerJsonPath = "cake6/composer.json"
        }
        myFixture.copyFileToProject("cake6/composer.json")

        setUpTestFiles()
    }

    abstract fun setUpTestFiles()

}