package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.core.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.view.asset.GotoAssetUsagesAction
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.testFramework.TestActionEvent

class GotoAssetUsagesActionTest : Cake2BaseTestCase() {

    override fun setUpTestFiles() {
    }

    private fun isVisibleIn(path: String): Boolean {
        val action = GotoAssetUsagesAction()
        val context = SimpleDataContext.builder()
            .add(CommonDataKeys.PROJECT, project)
            .add(CommonDataKeys.VIRTUAL_FILE, writeFile("cake2/$path", "").virtualFile)
            .build()
        val event = TestActionEvent.createTestEvent(action, context)
        action.update(event)
        return event.presentation.isEnabledAndVisible
    }

    fun `test visible in asset files under the webroot`() {
        assertTrue(isVisibleIn("app/webroot/css/shared.css"))
        assertTrue(isVisibleIn("app/webroot/js/app.js"))
        assertTrue(isVisibleIn("app/webroot/img/logo.png"))
        assertTrue(isVisibleIn("app/webroot/img/icons/data.json"))
        assertTrue(isVisibleIn("app/webroot/vendor/x.css"))
    }

    fun `test visible in a configured plugin webroot`() {
        configurePlugin(CakeTwoPluginConfig(pluginName = "Shop", pluginPath = "lib/Shop"))

        assertTrue(isVisibleIn("lib/Shop/webroot/css/plugin.css"))
    }

    fun `test hidden outside asset files`() {
        assertFalse(isVisibleIn("app/View/Movie/shown.ctp"))
        assertFalse(isVisibleIn("app/Controller/ShownController.php"))
        assertFalse(isVisibleIn("app/assets/shared.css"))
        assertFalse(isVisibleIn("app/webroot/index.php"))
        assertFalse(isVisibleIn("lib/Unconfigured/webroot/css/x.css"))
    }
}
