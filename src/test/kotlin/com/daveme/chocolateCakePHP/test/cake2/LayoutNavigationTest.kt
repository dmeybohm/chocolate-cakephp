package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.core.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.test.ViewNavigation
import com.daveme.chocolateCakePHP.view.template.viewFileOf
import com.daveme.chocolateCakePHP.view.variable.index.ViewVariableIndexService
import com.intellij.psi.PsiFile

class LayoutNavigationTest : Cake2BaseTestCase() {

    private val blog = "cake2/app/Plugin/Blog/View"
    private val navigation by lazy { ViewNavigation(myFixture) }

    override fun setUpTestFiles() {
        configurePlugin(CakeTwoPluginConfig(pluginName = "Blog", pluginPath = "app/Plugin/Blog"))
        myFixture.configureByFiles("cake2/app/Controller/AppController.php")
    }

    private fun blogController(name: String, members: String) =
        controller(name, members = members, directory = "cake2/app/Plugin/Blog/Controller")

    fun `test related items list every form naming the layout`() {
        controller("Articles", members = "public function index() { \$this->render('view', 'admin'); }")
        controller("Comments", members = "public function beforeFilter() { \$this->layout = 'admin'; }")
        controller("Tags", members = "public \$layout = 'admin';")
        val layout = template("Layouts/admin")

        assertEquals(
            setOf(
                "Controllers: ArticlesController::index()",
                "Controllers: CommentsController::beforeFilter()",
                "Controllers: TagsController",
            ),
            navigation.related(layout)
        )
    }

    fun `test toggle action opens the only controller naming the layout`() {
        controller("Articles", members = "public function index() { \$this->render('view', 'admin'); }")
        val layout = template("Layouts/admin")

        assertEquals("ArticlesController.php", navigation.toggle(layout).openedFile)
    }

    fun `test toggle action reports a layout nothing names`() {
        val layout = template("Layouts/admin")

        assertEquals("No related file found", navigation.toggle(layout).message)
    }

    fun `test views and elements naming the layout have their own groups`() {
        template("Articles/index", "\$this->layout = 'admin';")
        template("Elements/sidebar", "\$this->layout = 'admin';")
        val layout = template("Layouts/admin")

        assertEquals(setOf("Views: index.ctp", "Elements: sidebar.ctp"), navigation.related(layout))
    }

    fun `test layout in a data view directory lists the references to its name`() {
        controller("Articles", members = "public function index() { \$this->layout = 'default'; }")
        val layout = template("Layouts/json/default")

        assertEquals(setOf("Controllers: ArticlesController::index()"), navigation.related(layout))
    }

    fun `test plugin controller links to the plugin's layout when it exists`() {
        blogController("BlogPosts", "public function index() { \$this->layout = 'admin'; }")
        val appLayout = template("Layouts/admin")
        val blogLayout = template("Layouts/admin", directory = blog)

        assertEquals(setOf("Controllers: BlogPostsController::index()"), navigation.related(blogLayout))
        assertEquals(emptySet<String>(), navigation.related(appLayout))
    }

    fun `test plugin controller falls back to the app's layout`() {
        blogController("BlogPosts", "public function index() { \$this->layout = 'admin'; }")
        val appLayout = template("Layouts/admin")

        assertEquals(setOf("Controllers: BlogPostsController::index()"), navigation.related(appLayout))
    }

    fun `test app controller reaches a plugin layout through its prefix`() {
        controller("Articles", members = "public function index() { \$this->layout = 'Blog.admin'; }")
        controller("Pages", members = "public function index() { \$this->layout = 'admin'; }")
        val appLayout = template("Layouts/admin")
        val blogLayout = template("Layouts/admin", directory = blog)

        assertEquals(setOf("Controllers: ArticlesController::index()"), navigation.related(blogLayout))
        assertEquals(setOf("Controllers: PagesController::index()"), navigation.related(appLayout))
    }

    fun `test layout does not offer the variables of an action naming it`() {
        controller("Articles", members = """
            public function index() {
                ${'$'}this->layout = 'admin';
                ${'$'}this->set('actionVar', 1);
            }
        """.trimIndent())
        val layout = template("Layouts/admin", "echo \$this->element('shared', ['passed' => 1]);")
        val element = template("Elements/shared")
        val settings = Settings.getInstance(project)
        fun variables(file: PsiFile) = ViewVariableIndexService.lookupVariablesFromViewPathInSmartReadAction(
            project, settings, viewFileOf(project, settings, file.virtualFile)!!
        ).keys

        assertEquals(emptySet<String>(), variables(layout))
        assertEquals(setOf("passed"), variables(element))
    }

    fun `test method names are case insensitive`() {
        controller("Articles", members = "public function custom() { \$this->RENDER('view', 'admin'); }")
        val layout = template("Layouts/admin")

        assertEquals(setOf("Controllers: ArticlesController::custom()"), navigation.related(layout))
    }

    fun `test receivers other than this name no layout`() {
        controller("Articles", members = """
            public function index(${'$'}email, ${'$'}view) {
                ${'$'}email->layout = 'admin';
                ${'$'}view->render('x', 'admin');
            }
        """.trimIndent())
        template("Articles/other", "\$other->layout = 'admin';")
        val layout = template("Layouts/admin")

        assertEquals(emptySet<String>(), navigation.related(layout))
    }
}
