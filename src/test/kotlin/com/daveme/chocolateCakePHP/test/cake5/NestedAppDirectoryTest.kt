package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.test.BaseTestCase

class NestedAppDirectoryTest : BaseTestCase() {

    override val cakeMajorVersion = 5

    override fun setUp() {
        super.setUp()

        resetSettings {
            autoDetect = true
            cakeThreeOrLaterForceEnabled = true  // Force enable to bypass auto-detection
            cakeTwoForceEnabled = false
            appDirectory = "app/src5"  // Nested path
            composerJsonPath = "cake5_nested/composer.json"
        }
        myFixture.copyFileToProject("cake5_nested/composer.json")

        setUpTestFiles()
    }

    private fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake5_nested/app/src5/Controller/AppController.php",
            "cake5_nested/app/src5/Model/Table/MoviesTable.php",
            "cake5_nested/templates/Movie/index.php"
        )
    }

    fun `test completing a cake5 table with nested app directory`() {
        configure(writeFile("cake5_nested/app/src5/Controller/MovieController.php", """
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
        configure(writeFile("cake5_nested/app/src5/Controller/MovieController.php", """
        <?php
        namespace App\Controller;

        class MovieController extends AppController {
            public function index() {
                ${'$'}this->set('movie', 'test');
                ${'$'}this->set('otherVar', 'value');
            }
        }
        """.trimIndent()))

        configure(writeFile("cake5_nested/templates/Movie/index.php", """
        <?php
        echo ${'$'}<caret>
        """.trimIndent()))

        val strings = completions()
        assertTrue("Should contain movie variable", strings.contains("\$movie"))
    }
}
