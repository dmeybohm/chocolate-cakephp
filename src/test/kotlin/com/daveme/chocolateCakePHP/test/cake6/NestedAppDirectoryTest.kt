package com.daveme.chocolateCakePHP.test.cake6

import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.test.BaseTestCase

class NestedAppDirectoryTest : BaseTestCase() {

    override val cakeMajorVersion = 6

    override fun setUp() {
        super.setUp()

        resetSettings {
            autoDetect = true
            cakeThreeOrLaterForceEnabled = true  // Force enable to bypass auto-detection
            cakeTwoForceEnabled = false
            appDirectory = "app/src6"  // Nested path
            composerJsonPath = "cake6_nested/composer.json"
        }
        myFixture.copyFileToProject("cake6_nested/composer.json")

        setUpTestFiles()
    }

    private fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake6_nested/app/src6/Controller/AppController.php",
            "cake6_nested/app/src6/Model/Table/MoviesTable.php",
            "cake6_nested/templates/Movie/index.php"
        )
    }

    fun `test completing a cake6 table with nested app directory`() {
        configure(writeFile("cake6_nested/app/src6/Controller/MovieController.php", """
        <?php
        namespace App\Controller;

        class MovieController extends AppController {
            public function index() {
                ${'$'}this-><caret>
            }
        }
        """.trimIndent()))

        assertTrue(Settings.getInstance(myFixture.project).cakeThreeOrLaterEnabled)
        val strings = completions()
        assertTrue("Should contain Movies table", strings.contains("Movies"))
    }

    fun `test view variable completion with nested app directory`() {
        configure(writeFile("cake6_nested/app/src6/Controller/MovieController.php", """
        <?php
        namespace App\Controller;

        class MovieController extends AppController {
            public function index() {
                ${'$'}this->set('movie', 'test');
                ${'$'}this->set('otherVar', 'value');
            }
        }
        """.trimIndent()))

        configure(writeFile("cake6_nested/templates/Movie/index.php", """
        <?php
        echo ${'$'}<caret>
        """.trimIndent()))

        val strings = completions()
        assertTrue("Should contain movie variable", strings.contains("\$movie"))
    }
}
