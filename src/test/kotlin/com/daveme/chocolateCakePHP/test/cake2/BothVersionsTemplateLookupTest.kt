package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.core.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.test.BaseTestCase

/**
 * With both versions enabled, the templates of a controller are looked for by the conventions of
 * the app or plugin it is in, and not by those of the other app beside it.
 */
class BothVersionsTemplateLookupTest : BaseTestCase() {

    override val cakeMajorVersion = 2

    private val cakeTwoControllers = "cake2/app/Controller"
    private val cakeFiveControllers = "cake2/src/Controller"
    private val blogControllers = "cake2/plugins/Blog/Controller"

    private val cakeTwoView = "cake2/app/View"
    private val cakeFiveTemplates = "cake2/templates"
    private val blogView = "cake2/plugins/Blog/View"

    override fun setUp() {
        super.setUp()
        resetSettings {
            cakeTwoForceEnabled = true
            cakeThreeOrLaterForceEnabled = true
            cakeMajorVersion = 5
            cakeTwoAppDirectory = "app"
            appDirectory = "src"
            appNamespace = "\\App"
            composerJsonPath = "cake2/composer.json"
        }
        myFixture.copyFileToProject("cake2/composer.json")
        myFixture.configureByFiles("cake2/app/Controller/AppController.php")
        // Every CakePHP 3+ app has a View directory, for its view classes:
        writeFile("cake2/src/View/AppView.php", """
            <?php
            namespace App\View;
            class AppView {}
        """.trimIndent())
    }

    private fun cakeTwoController(directory: String = cakeTwoControllers) =
        controller("Posts", body = "echo 1;", directory = directory)

    private fun cakeFiveController() =
        controller("Posts", body = "echo 1;", namespace = "App\\Controller", directory = cakeFiveControllers)

    private fun configureBlog() =
        configurePlugin(CakeTwoPluginConfig(pluginName = "Blog", pluginPath = "plugins/Blog"))

    fun `test a CakePHP 2 controller goes only to the template in its View directory`() {
        writeFile("$cakeTwoView/Posts/index.ctp", "<?php echo 1;")
        template("Posts/index", directory = cakeFiveTemplates)
        assertEquals(listOf("app/View/Posts/index.ctp"), markerTargets(methodMarker(cakeTwoController())))
    }

    fun `test a CakePHP 2 controller offers to create its template only in its View directory`() {
        writeFile("$cakeTwoView/.keep", "")
        writeFile("$cakeFiveTemplates/.keep", "")
        assertEquals(listOf("app/View/Posts/index.ctp"), markerCreates(methodMarker(cakeTwoController())))
    }

    fun `test a CakePHP 2 controller with no View directory has no marker`() {
        writeFile("$cakeFiveTemplates/.keep", "")
        assertEmpty(controllerMarkers(methodName(cakeTwoController(), "index")))
    }

    fun `test a CakePHP 5 controller goes only to the template in its templates directory`() {
        writeFile("$cakeTwoView/Posts/index.ctp", "<?php echo 1;")
        template("Posts/index", directory = cakeFiveTemplates)
        assertEquals(listOf("templates/Posts/index.php"), markerTargets(methodMarker(cakeFiveController())))
    }

    fun `test a CakePHP 5 controller offers to create its template only in its templates directory`() {
        writeFile("$cakeTwoView/.keep", "")
        writeFile("$cakeFiveTemplates/.keep", "")
        assertEquals(listOf("templates/Posts/index.php"), markerCreates(methodMarker(cakeFiveController())))
    }

    fun `test a CakePHP 5 controller with no templates directory has no marker`() {
        writeFile("$cakeTwoView/.keep", "")
        assertEmpty(controllerMarkers(methodName(cakeFiveController(), "index")))
    }

    fun `test a configured CakePHP 2 plugin's controller goes only to the template in the plugin's View directory`() {
        configureBlog()
        writeFile("$blogView/Posts/index.ctp", "<?php echo 1;")
        template("Posts/index", directory = cakeFiveTemplates)
        assertEquals(listOf("plugins/Blog/View/Posts/index.ctp"), markerTargets(methodMarker(cakeTwoController(blogControllers))))
    }

    fun `test a configured CakePHP 2 plugin's controller offers to create its template in the plugin then the CakePHP 2 app`() {
        configureBlog()
        writeFile("$blogView/.keep", "")
        writeFile("$cakeTwoView/.keep", "")
        writeFile("$cakeFiveTemplates/.keep", "")
        assertEquals(
            listOf("plugins/Blog/View/Posts/index.ctp", "app/View/Posts/index.ctp"),
            markerCreates(methodMarker(cakeTwoController(blogControllers)))
        )
    }

    fun `test a configured CakePHP 2 plugin with no View directory goes only to the CakePHP 2 app's template`() {
        configureBlog()
        writeFile("$cakeTwoView/Posts/index.ctp", "<?php echo 1;")
        template("Posts/index", directory = cakeFiveTemplates)
        assertEquals(listOf("app/View/Posts/index.ctp"), markerTargets(methodMarker(cakeTwoController(blogControllers))))
    }
}
