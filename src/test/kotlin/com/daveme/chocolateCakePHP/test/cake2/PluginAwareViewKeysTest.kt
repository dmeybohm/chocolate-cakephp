package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.view.RenderingControllers
import com.daveme.chocolateCakePHP.view.viewFileOf
import com.daveme.chocolateCakePHP.view.viewvariableindex.ViewVariableIndexService
import com.intellij.psi.PsiFile

class PluginAwareViewKeysTest : Cake2BaseTestCase() {

    private val blog = "cake2/app/Plugin/Blog/View"
    private val settings get() = Settings.getInstance(project)

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake2/app/Controller/AppController.php")
    }

    private fun viewFile(file: PsiFile) = viewFileOf(project, settings, file.virtualFile)!!

    private fun variables(file: PsiFile): Set<String> =
        ViewVariableIndexService.lookupVariablesFromViewPathInSmartReadAction(project, settings, viewFile(file)).keys

    private fun appAndPluginControllers() {
        controller("Articles", members = "public function index() { \$this->set('appVar', 1); }")
        controller("BlogArticles", members = "public function index() { \$this->set('blogVar', 1); }", directory = "cake2/app/Plugin/Blog/Controller")
    }

    fun `test controllers of the same name keep their variables apart`() {
        controller("Articles", members = "public function index() { \$this->set('appVar', 1); }")
        controller("Articles", members = "public function index() { \$this->set('blogVar', 1); }", directory = "cake2/app/Plugin/Blog/Controller")
        val appTemplate = template("Articles/index")
        val blogTemplate = template("Articles/index", directory = blog)
        assertEquals(setOf("appVar"), variables(appTemplate))
        assertEquals(setOf("blogVar"), variables(blogTemplate))
    }

    fun `test plugin's element reached through a layout gets only the plugin's controllers`() {
        appAndPluginControllers()
        template("Layouts/default", "\$this->element('shared');")
        val appElement = template("Elements/shared")
        val blogElement = template("Elements/shared", directory = blog)

        val blogControllers = RenderingControllers.of(project, viewFile(blogElement))
        assertEquals(listOf("\\BlogArticlesController"), blogControllers)
        val appControllers = RenderingControllers.of(project, viewFile(appElement))
        assertTrue(appControllers.contains("\\ArticlesController"))
        assertFalse(appControllers.contains("\\BlogArticlesController"))
    }

    fun `test layout itself gets all controllers`() {
        appAndPluginControllers()
        val layout = template("Layouts/default")
        val controllers = RenderingControllers.of(project, viewFile(layout))
        assertTrue(controllers.containsAll(listOf("\\ArticlesController", "\\BlogArticlesController")))
    }

    fun `test element in a fallback template follows the rendering plugin controller`() {
        controller("Articles", members = "public function index() {}", directory = "cake2/app/Plugin/Blog/Controller")
        template("Articles/index", "\$this->element('shared');")
        val appElement = template("Elements/shared")
        val blogElement = template("Elements/shared", directory = blog)

        assertEquals(emptyList<String>(), RenderingControllers.of(project, viewFile(appElement)))
        assertEquals(listOf("\\ArticlesController"), RenderingControllers.of(project, viewFile(blogElement)))
    }
}
