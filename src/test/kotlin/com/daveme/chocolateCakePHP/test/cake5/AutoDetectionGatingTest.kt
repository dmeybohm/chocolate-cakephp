package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.test.BaseTestCase
import com.intellij.openapi.application.WriteAction
import com.intellij.openapi.project.guessProjectDir

/**
 * Proves that auto-detection from composer.json, rather than the forced
 * setting every other cake5 test uses, is what turns a real feature on.
 */
class AutoDetectionGatingTest : BaseTestCase() {

    override val cakeMajorVersion = 5

    override fun setUp() {
        super.setUp()

        resetSettings {
            autoDetect = true
            cakeThreeOrLaterForceEnabled = false  // Rely on detection
            cakeTwoForceEnabled = false
            // appDirectory left at its default; the nested path must come from composer.json.
        }

        myFixture.configureByFiles(
            "cake5_nested/app/src5/Controller/AppController.php",
            "cake5_nested/app/src5/Model/Table/MoviesTable.php",
            "cake5_nested/templates/Movie/index.php"
        )
    }

    private fun configureController() {
        configure(writeFile("cake5_nested/app/src5/Controller/MovieController.php", """
        <?php
        namespace App\Controller;

        class MovieController extends AppController {
            public function index() {
                ${'$'}this-><caret>
            }
        }
        """.trimIndent()))
    }

    fun `test table completion is enabled by composer json`() {
        val composerJson = writeFile("composer.json", """
            {
                "require": {
                    "cakephp/cakephp": "^5.0"
                },
                "autoload": {
                    "psr-4": {
                        "App\\": "app/src5/"
                    }
                }
            }
        """.trimIndent())

        // Guard: the detector reads composer.json from guessProjectDir(), which
        // must be the directory the light fixture writes into.
        assertEquals(
            myFixture.project.guessProjectDir()?.path,
            composerJson.virtualFile.parent.path
        )

        configureController()

        val settings = Settings.getInstance(myFixture.project)
        assertTrue("CakePHP should be detected from composer.json", settings.cakeThreeOrLaterEnabled)
        assertEquals("app/src5", settings.appDirectory)

        val strings = completions()
        assertTrue("Should contain Movies table", strings.contains("Movies"))
    }

    fun `test table completion is disabled without composer json`() {
        configureController()

        val settings = Settings.getInstance(myFixture.project)
        assertFalse("CakePHP should not be detected without composer.json", settings.cakeThreeOrLaterEnabled)

        // A null list means a single completion was auto-inserted without a
        // popup, which would hide a wrongly offered Movies table, so require
        // the popup. PHP's own member completions keep it non-empty.
        val strings = completions()
        assertFalse("Should not contain Movies table", strings.contains("Movies"))
    }

    fun `test fixture composer json without psr-4 falls back to default app directory`() {
        myFixture.copyFileToProject("composer.json", "composer.json")

        val settings = Settings.getInstance(myFixture.project)
        assertTrue("CakePHP should be detected from the fixture composer.json", settings.cakeThreeOrLaterEnabled)
        assertEquals("src", settings.appDirectory)
        assertEquals("\\App", settings.appNamespace)
    }

    private fun setComposerJsonPath(path: String) {
        updateSettings { composerJsonPath = path }
    }

    private fun composerJsonRequiring(constraint: String) = """
        {
            "require": {
                "cakephp/cakephp": "$constraint"
            }
        }
        """.trimIndent()

    fun `test changing the composer json path changes the detected version`() {
        writeFile("cake4app/composer.json", composerJsonRequiring("^4.0"))
        writeFile("cake2app/composer.json", composerJsonRequiring("2.10.*"))
        val settings = Settings.getInstance(myFixture.project)

        setComposerJsonPath("cake4app/composer.json")
        assertTrue(settings.cakeThreeOrLaterDetected)
        assertFalse(settings.cakeTwoDetected)

        setComposerJsonPath("cake2app/composer.json")
        assertFalse(settings.cakeThreeOrLaterDetected)
        assertTrue(settings.cakeTwoDetected)
    }

    fun `test creating and deleting the configured composer json moves the root`() {
        val settings = Settings.getInstance(myFixture.project)
        val projectDir = myFixture.project.guessProjectDir()
        setComposerJsonPath("cake5/composer.json")
        assertFalse(settings.cakeThreeOrLaterDetected)
        assertEquals(projectDir, settings.rootDirectory)

        val composerJson = writeFile("cake5/composer.json", composerJsonRequiring("^5.0")).virtualFile
        assertTrue(settings.cakeThreeOrLaterDetected)
        assertEquals(composerJson.parent, settings.rootDirectory)

        WriteAction.runAndWait<RuntimeException> { composerJson.delete(this) }
        assertFalse(settings.cakeThreeOrLaterDetected)
        assertEquals(projectDir, settings.rootDirectory)
    }
}
