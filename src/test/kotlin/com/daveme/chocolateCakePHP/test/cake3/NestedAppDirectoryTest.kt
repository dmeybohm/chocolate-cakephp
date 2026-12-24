package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.test.BaseTestCase

class NestedAppDirectoryTest : BaseTestCase() {

    override val cakeMajorVersion = 3

    override fun setUp() {
        super.setUp()

        resetSettings {
            autoDetect = true
            cakeThreeOrLaterForceEnabled = true  // Force enable to bypass auto-detection
            cakeTwoForceEnabled = false
            appDirectory = "app/src"  // Nested path
            composerJsonPath = "cake3_nested/composer.json"
        }
        myFixture.copyFileToProject("cake3_nested/composer.json")

        setUpTestFiles()
    }

    private fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake3_nested/app/src/Controller/AppController.php",
            "cake3_nested/app/src/Model/Table/MoviesTable.php",
            "cake3_nested/app/src/Template/Movie/index.ctp"
        )
    }

    fun `test completing a cake3 table with nested app directory`() {
        configure(writeFile("cake3_nested/app/src/Controller/MovieController.php", """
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
        configure(writeFile("cake3_nested/app/src/Controller/MovieController.php", """
        <?php
        namespace App\Controller;

        class MovieController extends AppController {
            public function index() {
                ${'$'}this->set('movie', 'test');
                ${'$'}this->set('otherVar', 'value');
            }
        }
        """.trimIndent()))

        configure(writeFile("cake3_nested/app/src/Template/Movie/index.ctp", """
        <?php
        echo ${'$'}<caret>
        """.trimIndent()))

        val strings = completions()
        assertTrue("Should contain movie variable", strings.contains("\$movie"))
    }
}
