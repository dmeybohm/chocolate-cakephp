package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.test.BaseTestCase

abstract class Cake2BaseTestCase : BaseTestCase() {

    override val cakeMajorVersion = 2
    override val controllerDirectory = "cake2/app/Controller"
    override val templatesDirectory = "cake2/app/View"
    override val templateExtension = "ctp"
    override val sourceDirectory = "cake2/app"
    override val helperParent = "AppHelper"
    override val routesPath = "cake2/app/Config/routes.php"

    override fun setUp() {
        super.setUp()

        resetSettings {
            cakeTwoForceEnabled = true
            autoDetect = false
            cakeTwoAppDirectory = "app"
            composerJsonPath = "cake2/composer.json"
        }
        myFixture.copyFileToProject("cake2/composer.json")

        setUpTestFiles()
    }

    abstract fun setUpTestFiles()
}
