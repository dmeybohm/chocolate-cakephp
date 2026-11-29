package com.daveme.chocolateCakePHP.test.cake4

import com.daveme.chocolateCakePHP.CakeThreePluginConfig
import com.daveme.chocolateCakePHP.test.BaseTestCase

abstract class Cake4BaseTestCase : BaseTestCase() {

    override val cakeMajorVersion = 4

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
