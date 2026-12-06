package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.ResolvedRouteTarget
import com.daveme.chocolateCakePHP.cake.RouteKey
import com.daveme.chocolateCakePHP.cake.RouteScope
import com.daveme.chocolateCakePHP.cake.RouteTarget
import com.daveme.chocolateCakePHP.cake.RouteValue
import com.daveme.chocolateCakePHP.cake.controllerClassFqn
import com.daveme.chocolateCakePHP.cake.resolveInScope
import com.daveme.chocolateCakePHP.test.configureByFilePathAndText
import com.intellij.openapi.application.WriteAction
import com.intellij.openapi.vfs.VfsUtil

/**
 * A project that requires CakePHP 6 gets the behaviour of CakePHP 5.
 */
class CakeSixForwardCompatTest : Cake5BaseTestCase() {

    override fun setUpTestFiles() {
        val composerJson = myFixture.findFileInTempDir("cake5/composer.json")
        WriteAction.runAndWait<RuntimeException> { VfsUtil.saveText(composerJson, """
            {
                "require": {
                    "cakephp/cakephp": "^6.0"
                }
            }
        """.trimIndent()) }
        myFixture.configureByFiles(
            "cake5/src5/Controller/AppController.php",
            "cake5/src5/Controller/MovieController.php",
            "cake5/src5/Controller/Admin/ReportsController.php",
            "cake5/templates/Movie/artist.php",
        )
    }

    private val settings: Settings get() = Settings.getInstance(myFixture.project)

    fun `test the detected major version is 6`() {
        assertEquals(6, settings.cakeMajorVersion)
    }

    fun `test a false prefix key is rejected by the route builder`() {
        assertNull(resolveInScope(settings, RouteTarget(prefix = RouteKey.False, controller = "Reports"), RouteScope("Probe", "Admin")))
    }

    fun `test a prefix is read as written`() {
        assertEquals(
            "\\App\\Controller\\admin\\ReportsController",
            controllerClassFqn(settings, ResolvedRouteTarget(RouteValue.Known(null), RouteValue.Known("admin"), "Reports", null))
        )
    }

    fun `test url keys are those of CakePHP 5`() {
        myFixture.configureByFilePathAndText("cake5/templates/Movie/artist.php", "<?php\necho \$this->Url->build(['_<caret>']);")
        val result = completions()
        assertContainsElements(result, "_https", "_path")
        assertDoesntContain(result, "_ssl")
    }
}
