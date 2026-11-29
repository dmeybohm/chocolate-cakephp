package com.daveme.chocolateCakePHP.test.cake4

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.test.BaseTestCase
import com.daveme.chocolateCakePHP.test.configureByFilePathAndText

class NestedAppDirectoryTest : BaseTestCase() {

    override val cakeMajorVersion = 4

    override fun setUp() {
        super.setUp()

        resetSettings {
            autoDetect = true
            cake3ForceEnabled = true  // Force enable to bypass auto-detection
            cake2ForceEnabled = false
            appDirectory = "app/src4"  // Nested path
            composerJsonPath = "cake4_nested/composer.json"
        }
        myFixture.copyFileToProject("cake4_nested/composer.json")

        setUpTestFiles()
    }

    private fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake4_nested/app/src4/Controller/AppController.php",
            "cake4_nested/app/src4/Model/Table/MoviesTable.php",
            "cake4_nested/templates/Movie/index.php"
        )
    }

    fun `test completing a cake4 table with nested app directory`() {
        myFixture.configureByFilePathAndText("cake4_nested/app/src4/Controller/MovieController.php", """
        <?php
        namespace App\Controller;

        class MovieController extends AppController {
            public function index() {
                ${'$'}this-><caret>
            }
        }
        """.trimIndent())

        assertTrue(Settings.getInstance(myFixture.project).cake3Enabled)
        myFixture.completeBasic()

        val strings = myFixture.lookupElementStrings
        assertNotNull("Completions should not be null", strings)
        assertTrue("Should contain Movies table", strings!!.contains("Movies"))
    }

    fun `test view variable completion with nested app directory`() {
        myFixture.configureByFilePathAndText("cake4_nested/app/src4/Controller/MovieController.php", """
        <?php
        namespace App\Controller;

        class MovieController extends AppController {
            public function index() {
                ${'$'}this->set('movie', 'test');
                ${'$'}this->set('otherVar', 'value');
            }
        }
        """.trimIndent())

        myFixture.configureByFilePathAndText("cake4_nested/templates/Movie/index.php", """
        <?php
        echo ${'$'}<caret>
        """.trimIndent())

        myFixture.completeBasic()

        val strings = myFixture.lookupElementStrings
        assertNotNull("Completions should not be null", strings)
        assertTrue("Should contain movie variable", strings!!.contains("\$movie"))
    }
}
