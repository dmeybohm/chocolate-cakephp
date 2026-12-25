package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.view.MissingViewFileInspection
import com.daveme.chocolateCakePHP.view.RenderingControllers
import com.daveme.chocolateCakePHP.view.TemplateGotoDeclarationHandler
import com.daveme.chocolateCakePHP.view.ViewCallKind
import com.daveme.chocolateCakePHP.view.viewCallResolution
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.psi.PsiFile

/**
 * A template name with a slash and no plugin prefix, given in a plugin, is looked up where CakePHP
 * renders it from.
 */
class PluginControllerSlashNameTest : Cake3BaseTestCase() {

    private val blog = "cake3/plugins/Blog/src/Template"

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake3/src/Controller/AppController.php")
        writeFile("$templatesDirectory/.keep", "")
        writeFile("$blog/.keep", "")
        configurePlugin(CakeThreeAndLaterPluginConfig(pluginName = "Blog", namespace = "\\Blog", pluginPath = "plugins/Blog"))
        myFixture.enableInspections(MissingViewFileInspection())
    }

    private fun blogController(body: String, name: String = "Articles", prefix: String = ""): PsiFile =
        controller(name, body = body, namespace = "Blog\\Controller" + (if (prefix.isEmpty()) "" else "\\$prefix"),
            directory = "cake3/plugins/Blog/src/Controller" + (if (prefix.isEmpty()) "" else "/$prefix"))

    private fun warned(file: PsiFile) = highlights(file, HighlightSeverity.WEAK_WARNING, "View file").map { it.first }

    private fun goto(file: PsiFile, name: String = "Sub/viewAll") = gotoPathsAt(TemplateGotoDeclarationHandler(), file, name)

    private fun renderCreates(file: PsiFile, name: String): List<String> =
        viewCallResolution(Settings.getInstance(project), file.virtualFile, ViewCallKind.RENDER, name)!!
            .createLocations.map { fixturePath(it.fullPath) }

    // Controllers and cells

    fun `test a name with a slash is under the templates root of the plugin then the app`() {
        assertEquals(
            listOf("plugins/Blog/src/Template/Sub/viewAll.ctp", "src/Template/Sub/viewAll.ctp"),
            markerCreates(callMarker(blogController("\$this->render('Sub/viewAll');")))
        )
    }

    fun `test a name with a slash given to setTemplate is under the templates root`() {
        assertEquals(
            listOf("plugins/Blog/src/Template/Sub/viewAll.ctp", "src/Template/Sub/viewAll.ctp"),
            markerCreates(callMarker(blogController("\$this->viewBuilder()->setTemplate('Sub/viewAll');")))
        )
    }

    fun `test a name without a slash stays under the controller's directory`() {
        assertEquals(
            listOf("plugins/Blog/src/Template/Articles/other.ctp", "src/Template/Articles/other.ctp"),
            markerCreates(callMarker(blogController("\$this->render('other');")))
        )
    }

    fun `test a name with a slash in an app controller stays under the controller's directory`() {
        assertEquals(
            listOf("src/Template/Pages/Sub/viewAll.ctp"),
            markerCreates(callMarker(controller("Pages", body = "\$this->render('Sub/viewAll');")))
        )
    }

    fun `test a name with a slash is under a template path, then the templates root`() {
        val file = blogController("\$this->viewBuilder()->setTemplatePath('Gadgets');\n\$this->render('Sub/viewAll');")
        assertEquals(
            listOf(
                "plugins/Blog/src/Template/Gadgets/Sub/viewAll.ctp", "src/Template/Gadgets/Sub/viewAll.ctp",
                "plugins/Blog/src/Template/Sub/viewAll.ctp", "src/Template/Sub/viewAll.ctp",
            ),
            markerCreates(callMarker(file))
        )
    }

    fun `test a name with a slash under a routing prefix is under the prefixed directory`() {
        assertEquals(
            listOf("plugins/Blog/src/Template/Admin/Articles/Sub/viewAll.ctp", "src/Template/Admin/Articles/Sub/viewAll.ctp"),
            markerCreates(callMarker(blogController("\$this->render('Sub/viewAll');", prefix = "Admin")))
        )
    }

    fun `test a name with a slash in a plugin's cell is under the cell's directory`() {
        val file = sourceClass("View/Cell/LampCell", "public function display() { \$this->viewBuilder()->setTemplate('Sub/viewAll'); }",
            parent = "\\Cake\\View\\Cell", source = "cake3/plugins/Blog/src", namespace = "Blog")
        assertEquals(
            listOf("plugins/Blog/src/Template/Cell/Lamp/Sub/viewAll.ctp", "src/Template/Cell/Lamp/Sub/viewAll.ctp"),
            markerCreates(callMarker(file))
        )
    }

    fun `test the data views of a name at the templates root are before the whole name`() {
        val marker = callMarker(blogController("\$this->render('Sub/viewAll');"))
        assertEquals(
            listOf(
                "plugins/Blog/src/Template/json/Sub/viewAll.ctp", "src/Template/json/Sub/viewAll.ctp",
                "plugins/Blog/src/Template/xml/Sub/viewAll.ctp", "src/Template/xml/Sub/viewAll.ctp",
            ),
            viewPopup(marker).dataViews.map { fixturePath(it.fullPath) }
        )
    }

    fun `test the markers of the action and the call go to the plugin's template`() {
        template("Sub/viewAll", directory = blog)
        template("Articles/Sub/viewAll", directory = blog)
        val file = blogController("\$this->render('Sub/viewAll');")
        assertEquals(listOf("plugins/Blog/src/Template/Sub/viewAll.ctp"), markerTargets(callMarker(file)))
        assertEquals(listOf("plugins/Blog/src/Template/Sub/viewAll.ctp"), markerTargets(methodMarker(file)))
    }

    fun `test goto declaration goes to the override, the plugin's template and the app's`() {
        template("Sub/viewAll", directory = blog)
        template("Plugin/Blog/Sub/viewAll")
        template("Sub/viewAll")
        assertEquals(
            listOf("src/Template/Plugin/Blog/Sub/viewAll.ctp", "plugins/Blog/src/Template/Sub/viewAll.ctp", "src/Template/Sub/viewAll.ctp"),
            goto(blogController("\$this->render('Sub/viewAll');"))
        )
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
        assertEquals(setOf("plugins/Blog/src/Controller/ArticlesController.php"), referringPaths(template("Sub/viewAll", directory = blog)))
        assertEmpty(referringPaths(template("Articles/Sub/viewAll", directory = blog)))
    }

    fun `test the plugin's template at the root is linked to setTemplate`() {
        blogController("\$this->viewBuilder()->setTemplate('Sub/viewAll');")
        assertEquals(setOf("plugins/Blog/src/Controller/ArticlesController.php"), referringPaths(template("Sub/viewAll", directory = blog)))
    }

    fun `test an app controller's template is linked under the controller's directory`() {
        controller("Pages", body = "\$this->render('Sub/viewAll');")
        assertEquals(setOf("src/Controller/PagesController.php"), referringPaths(template("Pages/Sub/viewAll")))
        assertEmpty(referringPaths(template("Sub/viewAll")))
    }

    // View files

    fun `test a name with a slash in a plugin's template goes to the plugin's templates root`() {
        blogController("echo 1;")
        template("Sub/viewAll", directory = blog)
        template("Articles/Sub/viewAll", directory = blog)
        val file = template("Articles/index", "\$this->render('Sub/viewAll');", directory = blog)
        assertEquals(listOf("plugins/Blog/src/Template/Sub/viewAll.ctp"), goto(file))
    }

    fun `test a prefixed name with a slash in an app template goes to the plugin's templates root`() {
        controller("Pages", body = "echo 1;")
        template("Sub/viewAll", directory = blog)
        template("Pages/Sub/viewAll", directory = blog)
        val file = template("Pages/index", "\$this->render('Blog.Sub/viewAll');")
        assertEquals(listOf("plugins/Blog/src/Template/Sub/viewAll.ctp"), goto(file, "Blog.Sub/viewAll"))
    }

    fun `test a name with a slash in a template with no known controller is under its directory`() {
        val file = template("Articles/index", directory = blog)
        assertEquals(listOf("plugins/Blog/src/Template/Articles/Sub/viewAll.ctp", "src/Template/Articles/Sub/viewAll.ctp"), renderCreates(file, "Sub/viewAll"))
    }

    fun `test a name with a slash in a template under a routing prefix is under its directory`() {
        blogController("echo 1;", prefix = "Admin")
        val file = template("Admin/Articles/index", directory = blog)
        assertEquals(listOf("plugins/Blog/src/Template/Admin/Articles/Sub/viewAll.ctp", "src/Template/Admin/Articles/Sub/viewAll.ctp"), renderCreates(file, "Sub/viewAll"))
    }

    fun `test a name with a slash in a plugin's data view is under the data view directory`() {
        blogController("echo 1;")
        val file = template("Articles/json/index", directory = blog)
        assertEquals(listOf("plugins/Blog/src/Template/json/Sub/viewAll.ctp", "src/Template/json/Sub/viewAll.ctp"), renderCreates(file, "Sub/viewAll"))
    }

    fun `test a name with a slash in a template two controllers render goes to the target of each`() {
        controller("Joint", body = "echo 1;")
        blogController("echo 1;", name = "Joint")
        template("Joint/Sub/viewAll")
        template("Sub/viewAll", directory = blog)
        val file = template("Joint/index", "\$this->render('Sub/viewAll');")
        assertEquals(setOf("src/Template/Joint/Sub/viewAll.ctp", "plugins/Blog/src/Template/Sub/viewAll.ctp"), goto(file).toSet())
    }

    fun `test a name in a template two controllers render is reported only when neither has a target`() {
        controller("Joint", body = "echo 1;")
        blogController("echo 1;", name = "Joint")
        val file = template("Joint/index", "\$this->render('Sub/viewAll');")
        assertEquals(listOf("'Sub/viewAll'"), warned(file))
        template("Sub/viewAll", directory = blog)
        assertEmpty(warned(file))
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
        assertEquals(setOf("src/Template/Pages/index.ctp"), referringPaths(file))
        assertEquals(setOf("fromAction", "fromCaller"), viewVariablesOf(file))
    }

    fun `test the app's template of a template two controllers render has only the app's variables`() {
        controller("Joint", body = "\$this->set('fromApp', 1);")
        blogController("\$this->set('fromPlugin', 1);", name = "Joint")
        template("Joint/index", "\$this->set('fromCaller', 1);\necho \$this->render('Sub/viewAll');")
        val file = template("Joint/Sub/viewAll")
        assertEquals(setOf("src/Template/Joint/index.ctp"), referringPaths(file))
        assertEquals(1, RenderingControllers.of(project, viewFile(file)).size)
        assertEquals(setOf("fromApp", "fromCaller"), viewVariablesOf(file))
    }

    fun `test a relative name from outside the controller's directory gives no variables`() {
        controller("Pages", body = "\$this->set('fromAction', 1);\n\$this->render('/Shared/outer');")
        template("Shared/outer", "\$this->set('fromCaller', 1);\necho \$this->render('other');")
        assertNotLinked(template("Shared/other"))
    }
}
