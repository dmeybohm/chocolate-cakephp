package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.CakeThreePluginConfig
import com.daveme.chocolateCakePHP.test.BaseTestCase

abstract class Cake3BaseTestCase : BaseTestCase() {

    override val cakeMajorVersion = 3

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