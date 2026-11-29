package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.CakeThreePluginConfig
import com.daveme.chocolateCakePHP.test.BaseTestCase

abstract class Cake5BaseTestCase : BaseTestCase()  {

    override val cakeMajorVersion = 5
    override val controllerDirectory = "cake5/src5/Controller"
    override val templatesDirectory = "cake5/templates"
    override val controllerNamespace: String? = "App\\Controller"

    override fun setUp() {
        super.setUp()

        resetSettings {
            cake3ForceEnabled = true
            cake2ForceEnabled = false
            appDirectory = "src5"
            pluginConfigs = listOf(CakeThreePluginConfig(
                namespace = "\\TestPlugin",
                pluginPath = "vendor/test/test_plugin"
            ))
            composerJsonPath = "cake5/composer.json"
        }
        myFixture.copyFileToProject("cake5/composer.json")

        setUpTestFiles()
    }

    abstract fun setUpTestFiles()

}