package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.core.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.view.MissingViewFileInspection
import com.daveme.chocolateCakePHP.view.RenderingControllers
import com.daveme.chocolateCakePHP.view.TemplateGotoDeclarationHandler
import com.daveme.chocolateCakePHP.view.ViewCallKind
import com.daveme.chocolateCakePHP.view.viewCallResolution
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.psi.PsiFile

/**
 * A template name with a slash and no plugin prefix, given in a plugin, is looked up where
 * CakePHP 2 renders it from.
 */
class PluginControllerSlashNameTest : Cake2BaseTestCase() {

    private val blog = "cake2/app/Plugin/Blog/View"

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake2/app/Controller/AppController.php")
        writeFile("$templatesDirectory/.keep", "")
        writeFile("$blog/.keep", "")
        configurePlugin(CakeTwoPluginConfig(pluginName = "Blog", pluginPath = "app/Plugin/Blog"))
        myFixture.enableInspections(MissingViewFileInspection())
    }

    private fun blogController(body: String, name: String = "Articles"): PsiFile =
        controller(name, body = body, directory = "cake2/app/Plugin/Blog/Controller")

    private fun warned(file: PsiFile) = highlights(file, HighlightSeverity.WEAK_WARNING, "View file").map { it.first }

    private fun goto(file: PsiFile, name: String = "Sub/viewAll") = gotoPathsAt(TemplateGotoDeclarationHandler(), file, name)

    // Controllers

    fun `test a name with a slash is under the templates root of the plugin then the app`() {
        assertEquals(
            listOf("app/Plugin/Blog/View/Sub/viewAll.ctp", "app/View/Sub/viewAll.ctp"),
            markerCreates(callMarker(blogController("\$this->render('Sub/viewAll');")))
        )
    }

    fun `test a view property with a slash is under the templates root`() {
        template("Sub/viewAll", directory = blog)
        template("Articles/Sub/viewAll", directory = blog)
        assertEquals(listOf("app/Plugin/Blog/View/Sub/viewAll.ctp"), goto(blogController("\$this->view = 'Sub/viewAll';")))
    }

    fun `test a name with a slash in an app controller stays under the controller's directory`() {
        assertEquals(
            listOf("app/View/Pages/Sub/viewAll.ctp"),
            markerCreates(callMarker(controller("Pages", body = "\$this->render('Sub/viewAll');")))
        )
    }

    fun `test a name at the templates root offers no data views`() {
        assertEmpty(viewPopup(callMarker(blogController("\$this->render('Sub/viewAll');"))).dataViews)
    }

    fun `test the markers of the action and the call go to the plugin's template`() {
        template("Sub/viewAll", directory = blog)
        template("Articles/Sub/viewAll", directory = blog)
        val file = blogController("\$this->render('Sub/viewAll');")
        assertEquals(listOf("app/Plugin/Blog/View/Sub/viewAll.ctp"), markerTargets(callMarker(file)))
        assertEquals(listOf("app/Plugin/Blog/View/Sub/viewAll.ctp"), markerTargets(methodMarker(file)))
    }

    fun `test an existing template at the templates root is not reported`() {
        template("Sub/viewAll", directory = blog)
        assertEmpty(warned(blogController("\$this->render('Sub/viewAll');")))
    }

    fun `test a template only under the controller's directory is reported`() {
        template("Articles/Sub/viewAll", directory = blog)
        assertEquals(listOf("'Sub/viewAll'"), warned(blogController("\$this->render('Sub/viewAll');")))
    }

    // The index

    fun `test the plugin's template at the root is linked to the controller`() {
        blogController("\$this->render('Sub/viewAll');")
        assertEquals(setOf("app/Plugin/Blog/Controller/ArticlesController.php"), referringPaths(template("Sub/viewAll", directory = blog)))
        assertEmpty(referringPaths(template("Articles/Sub/viewAll", directory = blog)))
    }

    fun `test the plugin's template at the root is linked to a view property`() {
        blogController("\$this->view = 'Sub/viewAll';")
        assertEquals(setOf("app/Plugin/Blog/Controller/ArticlesController.php"), referringPaths(template("Sub/viewAll", directory = blog)))
    }

    fun `test an app controller's template is linked under the controller's directory`() {
        controller("Pages", body = "\$this->render('Sub/viewAll');")
        assertEquals(setOf("app/Controller/PagesController.php"), referringPaths(template("Pages/Sub/viewAll")))
        assertEmpty(referringPaths(template("Sub/viewAll")))
    }

    // View files

    fun `test a name with a slash in a plugin's template goes to the plugin's templates root`() {
        blogController("echo 1;")
        template("Sub/viewAll", directory = blog)
        template("Articles/Sub/viewAll", directory = blog)
        val file = template("Articles/index", "\$this->render('Sub/viewAll');", directory = blog)
        assertEquals(listOf("app/Plugin/Blog/View/Sub/viewAll.ctp"), goto(file))
    }

    fun `test a prefixed name with a slash in an app template goes to the plugin's templates root`() {
        controller("Pages", body = "echo 1;")
        template("Sub/viewAll", directory = blog)
        template("Pages/Sub/viewAll", directory = blog)
        val file = template("Pages/index", "\$this->render('Blog.Sub/viewAll');")
        assertEquals(listOf("app/Plugin/Blog/View/Sub/viewAll.ctp"), goto(file, "Blog.Sub/viewAll"))
    }

    fun `test a name with a slash in a plugin's data view is not under the data view directory`() {
        blogController("echo 1;")
        val file = template("Articles/json/index", directory = blog)
        val resolution = viewCallResolution(Settings.getInstance(project), file.virtualFile, ViewCallKind.RENDER, "Sub/viewAll")!!
        assertEquals(
            listOf("app/Plugin/Blog/View/Sub/viewAll.ctp", "app/View/Sub/viewAll.ctp"),
            resolution.createLocations.map { fixturePath(it.fullPath) }
        )
    }

    fun `test a name with a slash in a template two controllers render goes to the target of each`() {
        controller("Joint", body = "echo 1;")
        blogController("echo 1;", name = "Joint")
        template("Joint/Sub/viewAll")
        template("Sub/viewAll", directory = blog)
        val file = template("Joint/index", "\$this->render('Sub/viewAll');")
        assertEquals(setOf("app/View/Joint/Sub/viewAll.ctp", "app/Plugin/Blog/View/Sub/viewAll.ctp"), goto(file).toSet())
    }

    // Links back from a view file's render()

    private fun assertNotLinked(file: PsiFile) {
        assertEmpty(referringPaths(file))
        assertEmpty(RenderingControllers.of(project, viewFile(file)))
        assertEmpty(viewVariablesOf(file))
    }

    fun `test the template under the directory of a plugin's calling template is not linked to it`() {
        blogController("\$this->set('fromAction', 1);")
        template("Articles/index", "\$this->set('fromCaller', 1);\necho \$this->render('Sub/viewAll');", directory = blog)
        template("Sub/viewAll", directory = blog)
        assertNotLinked(template("Articles/Sub/viewAll", directory = blog))
    }

    fun `test the template under the directory of an app template is not linked to a prefixed name`() {
        controller("Pages", body = "\$this->set('fromAction', 1);")
        template("Pages/index", "\$this->set('fromCaller', 1);\necho \$this->render('Blog.Sub/viewAll');")
        template("Sub/viewAll", directory = blog)
        assertNotLinked(template("Pages/Sub/viewAll", directory = blog))
    }

    fun `test the template under the directory of an app's calling template is linked to it`() {
        controller("Pages", body = "\$this->set('fromAction', 1);")
        template("Pages/index", "\$this->set('fromCaller', 1);\necho \$this->render('Sub/viewAll');")
        template("Sub/viewAll")
        val file = template("Pages/Sub/viewAll")
        assertEquals(setOf("app/View/Pages/index.ctp"), referringPaths(file))
        assertEquals(setOf("fromAction", "fromCaller"), viewVariablesOf(file))
    }

    fun `test the app's template of a template two controllers render has only the app's variables`() {
        controller("Joint", body = "\$this->set('fromApp', 1);")
        blogController("\$this->set('fromPlugin', 1);", name = "Joint")
        template("Joint/index", "\$this->set('fromCaller', 1);\necho \$this->render('Sub/viewAll');")
        val file = template("Joint/Sub/viewAll")
        assertEquals(setOf("app/View/Joint/index.ctp"), referringPaths(file))
        assertEquals(1, RenderingControllers.of(project, viewFile(file)).size)
        assertEquals(setOf("fromApp", "fromCaller"), viewVariablesOf(file))
    }

    fun `test a relative name from outside the controller's directory gives no variables`() {
        controller("Pages", body = "\$this->set('fromAction', 1);\n\$this->render('/Shared/outer');")
        template("Shared/outer", "\$this->set('fromCaller', 1);\necho \$this->render('other');")
        assertNotLinked(template("Shared/other"))
    }
}
