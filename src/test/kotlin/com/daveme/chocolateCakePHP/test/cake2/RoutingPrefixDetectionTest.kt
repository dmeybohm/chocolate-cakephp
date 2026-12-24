package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.routing.CakeTwoRouteRules

class RoutingPrefixDetectionTest : Cake2BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake2/app/Config/core.php")
    }

    private fun detected(): Set<String> =
        CakeTwoRouteRules.detectedPrefixes(project, Settings.getInstance(project))

    fun `test detects the prefixes written in core`() {
        assertEquals(setOf("admin"), detected())
    }

    fun `test detects a prefix a route registers`() {
        writeFile(
            "cake2/app/Config/routes.php",
            "<?php\nRouter::connect('/m', array('prefix' => 'manager', 'controller' => 'articles'));"
        )
        assertEquals(setOf("admin", "manager"), detected())
    }

    fun `test does not include the prefixes of the settings`() {
        updateSettings { cakeTwoRoutingPrefixes = "staff" }
        assertEquals(setOf("admin"), detected())
    }

    fun `test detects nothing without an app directory`() {
        updateSettings { cakeTwoAppDirectory = "missing" }
        assertEquals(emptySet<String>(), detected())
    }
}
