package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.routing.ResolvedRouteTarget
import com.daveme.chocolateCakePHP.routing.RouteKey
import com.daveme.chocolateCakePHP.routing.RouteScope
import com.daveme.chocolateCakePHP.routing.RouteTarget
import com.daveme.chocolateCakePHP.routing.RouteValue
import com.daveme.chocolateCakePHP.routing.controllerClassFqn
import com.daveme.chocolateCakePHP.routing.resolveInScope
import com.daveme.chocolateCakePHP.routing.routeTargetControllers
import com.jetbrains.php.PhpIndex

/**
 * CakePHP 3 camelizes a routing prefix before CakePHP 5 reads it as written.
 */
class RouteTargetPrefixSpellingTest : Cake3BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake3/src/Controller/AppController.php",
            "cake3/src/Controller/Admin/ReportsController.php",
        )
    }

    private val settings: Settings get() = Settings.getInstance(myFixture.project)

    fun `test the detected major version is 3`() {
        assertEquals(3, settings.cakeMajorVersion)
    }

    fun `test a lower case prefix names the camelized namespace`() {
        assertEquals(
            "\\App\\Controller\\Admin\\Reports\\ThingsController",
            controllerClassFqn(settings, ResolvedRouteTarget(RouteValue.Known(null), RouteValue.Known("admin/reports"), "Things", null))
        )
        val found = routeTargetControllers(
            settings, PhpIndex.getInstance(myFixture.project),
            ResolvedRouteTarget(RouteValue.Known(null), RouteValue.Known("admin"), "Reports", null)
        ).map { it.fqn }
        assertEquals(listOf("\\App\\Controller\\Admin\\ReportsController"), found)
    }

    fun `test a false prefix key is an explicit none`() {
        assertEquals(
            ResolvedRouteTarget(RouteValue.Known("Probe"), RouteValue.Known(null), "Reports", null),
            resolveInScope(settings, RouteTarget(prefix = RouteKey.False, controller = "Reports"), RouteScope("Probe", "Admin"))
        )
        assertNull(resolveInScope(settings, RouteTarget(plugin = RouteKey.False, controller = "Reports"), RouteScope("Probe", "Admin")))
    }
}
