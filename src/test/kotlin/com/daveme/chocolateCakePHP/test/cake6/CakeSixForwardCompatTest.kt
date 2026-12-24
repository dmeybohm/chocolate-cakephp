package com.daveme.chocolateCakePHP.test.cake6

import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.routing.ResolvedRouteTarget
import com.daveme.chocolateCakePHP.routing.RouteKey
import com.daveme.chocolateCakePHP.routing.RouteScope
import com.daveme.chocolateCakePHP.routing.RouteTarget
import com.daveme.chocolateCakePHP.routing.RouteValue
import com.daveme.chocolateCakePHP.routing.controllerClassFqn
import com.daveme.chocolateCakePHP.routing.resolveInScope

/**
 * A project that requires CakePHP 6 gets the behaviour of CakePHP 5.
 */
class CakeSixForwardCompatTest : Cake6BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake6/src6/Controller/AppController.php",
            "cake6/src6/Controller/MovieController.php",
            "cake6/src6/Controller/Admin/ReportsController.php",
            "cake6/templates/Movie/artist.php",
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
        configure(writeFile("cake6/templates/Movie/artist.php", "<?php\necho \$this->Url->build(['_<caret>']);"))
        val result = completions()
        assertContainsElements(result, "_https", "_path")
        assertDoesntContain(result, "_ssl")
    }
}
