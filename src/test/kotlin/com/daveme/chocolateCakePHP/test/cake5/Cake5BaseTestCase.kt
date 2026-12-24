package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.test.BaseTestCase

abstract class Cake5BaseTestCase : BaseTestCase()  {

    override val cakeMajorVersion = 5
    override val controllerDirectory = "cake5/src5/Controller"
    override val templatesDirectory = "cake5/templates"
    override val controllerNamespace: String? = "App\\Controller"
    override val sourceDirectory = "cake5/src5"
    override val appNamespace: String? = "App"
    override val routesPath = "cake5/config/routes.php"

    override fun setUp() {
        super.setUp()

        resetSettings {
            cakeThreeOrLaterForceEnabled = true
            cakeTwoForceEnabled = false
            appDirectory = "src5"
            pluginConfigs = listOf(CakeThreeAndLaterPluginConfig(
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
