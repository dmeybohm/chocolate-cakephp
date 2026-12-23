package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.test.BaseTestCase

/**
 * With both versions enabled, the templates of a controller are looked for by the conventions of
 * the app it is in, and not by those of the other app beside it.
 */
class BothVersionsTemplateLookupTest : BaseTestCase() {

    override val cakeMajorVersion = 2

    private val cakeTwoControllers = "cake2/app/Controller"
    private val cakeFiveControllers = "cake2/src/Controller"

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
        writeFile("cake2/app/View/.keep", "")
        writeFile("cake2/templates/.keep", "")
        // Every CakePHP 3+ app has a View directory, for its view classes:
        writeFile("cake2/src/View/AppView.php", """
            <?php
            namespace App\View;
            class AppView {}
        """.trimIndent())
    }

    fun `test a CakePHP 2 controller goes only to the template in its View directory`() {
        writeFile("cake2/app/View/Posts/index.ctp", "<?php echo 1;")
        template("Posts/index", directory = "cake2/templates")
        val file = controller("Posts", body = "echo 1;", directory = cakeTwoControllers)
        assertEquals(listOf("app/View/Posts/index.ctp"), markerTargets(methodMarker(file)))
    }

    fun `test a CakePHP 2 controller offers to create its template only in its View directory`() {
        val file = controller("Posts", body = "echo 1;", directory = cakeTwoControllers)
        assertEquals(listOf("app/View/Posts/index.ctp"), markerCreates(methodMarker(file)))
    }

    fun `test a CakePHP 5 controller goes only to the template in its templates directory`() {
        writeFile("cake2/app/View/Posts/index.ctp", "<?php echo 1;")
        template("Posts/index", directory = "cake2/templates")
        val file = controller("Posts", body = "echo 1;", namespace = "App\\Controller", directory = cakeFiveControllers)
        assertEquals(listOf("templates/Posts/index.php"), markerTargets(methodMarker(file)))
    }

    fun `test a CakePHP 5 controller offers to create its template only in its templates directory`() {
        val file = controller("Posts", body = "echo 1;", namespace = "App\\Controller", directory = cakeFiveControllers)
        assertEquals(listOf("templates/Posts/index.php"), markerCreates(methodMarker(file)))
    }
}
