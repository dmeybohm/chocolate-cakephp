package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.view.GotoAssetUsagesAction
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.testFramework.TestActionEvent

class GotoAssetUsagesActionTest : Cake5BaseTestCase() {

    override fun setUpTestFiles() {
    }

    private fun isVisibleIn(path: String): Boolean {
        val file = myFixture.addFileToProject("cake5/$path", "").virtualFile
        val action = GotoAssetUsagesAction()
        val context = SimpleDataContext.builder()
            .add(CommonDataKeys.PROJECT, project)
            .add(CommonDataKeys.VIRTUAL_FILE, file)
            .build()
        val event = TestActionEvent.createTestEvent(action, context)
        action.update(event)
        return event.presentation.isEnabledAndVisible
    }

    fun `test visible in asset files under the webroot`() {
        assertTrue(isVisibleIn("webroot/css/shared.css"))
        assertTrue(isVisibleIn("webroot/js/app.js"))
        assertTrue(isVisibleIn("webroot/img/logo.png"))
        assertTrue(isVisibleIn("webroot/img/icons/data.json"))
        assertTrue(isVisibleIn("webroot/vendor/x.css"))
    }

    fun `test visible in a configured plugin webroot`() {
        assertTrue(isVisibleIn("vendor/test/test_plugin/webroot/css/plugin.css"))
    }

    fun `test hidden outside asset files`() {
        assertFalse(isVisibleIn("templates/Movie/shown.php"))
        assertFalse(isVisibleIn("src5/Controller/ShownController.php"))
        assertFalse(isVisibleIn("assets/shared.css"))
        assertFalse(isVisibleIn("webroot/index.php"))
        assertFalse(isVisibleIn("plugins/Unconfigured/webroot/css/x.css"))
    }
}
