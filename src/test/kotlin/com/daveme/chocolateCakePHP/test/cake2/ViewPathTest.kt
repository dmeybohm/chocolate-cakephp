package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.core.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.test.ViewNavigation
import com.daveme.chocolateCakePHP.view.template.TemplateGotoDeclarationHandler
import com.daveme.chocolateCakePHP.view.template.index.ViewFileDataIndexer
import com.intellij.psi.PsiFile
import com.intellij.util.indexing.FileContentImpl

/**
 * A `$this->viewPath` assignment in an action sets the path its templates are under.
 */
class ViewPathTest : Cake2BaseTestCase() {

    private val blog = "cake2/app/Plugin/Blog/View"
    private val setPath = "\$this->viewPath = 'Shared';\n"
    private val navigation by lazy { ViewNavigation(myFixture) }

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake2/app/Controller/AppController.php")
        writeFile("$templatesDirectory/.keep", "")
        writeFile("$blog/.keep", "")
        configurePlugin(CakeTwoPluginConfig(pluginName = "Blog", pluginPath = "app/Plugin/Blog"))
    }

    private fun blogController(body: String): PsiFile =
        controller("Articles", body = body, directory = "cake2/app/Plugin/Blog/Controller")

    // The template keys the index has for the controller, with the plugin its names give:
    private fun keys(file: PsiFile): Set<String> =
        ViewFileDataIndexer.map(FileContentImpl.createByFile(file.virtualFile, project))
            .flatMap { (key, references) -> references.map { listOfNotNull(it.pluginPrefix, key).joinToString(".") } }
            .toSet()

    private fun goto(file: PsiFile, name: String) = gotoPathsAt(TemplateGotoDeclarationHandler(), file, name)

    // The index

    fun `test the path alone moves the action's own template`() {
        assertEquals(setOf("Movie/index", "Shared/index"), keys(controller(body = setPath)))
    }

    fun `test the path applies to a view property after it`() {
        assertEquals(
            setOf("Movie/index", "Shared/index", "Movie/custom", "Shared/custom"),
            keys(controller(body = setPath + "\$this->view = 'custom';"))
        )
    }

    fun `test the path applies to a view property before it`() {
        assertEquals(
            setOf("Movie/index", "Shared/index", "Movie/custom", "Shared/custom"),
            keys(controller(body = "\$this->view = 'custom';\n" + setPath))
        )
    }

    fun `test the path applies to a render after it`() {
        assertEquals(
            setOf("Movie/index", "Shared/index", "Movie/custom", "Shared/custom"),
            keys(controller(body = setPath + "\$this->render('custom');"))
        )
    }

    fun `test the path does not apply to a render before it`() {
        assertEquals(
            setOf("Movie/index", "Shared/index", "Movie/custom"),
            keys(controller(body = "\$this->render('custom');\n" + setPath))
        )
    }

    fun `test every path in the action is indexed`() {
        assertEquals(
            setOf("Movie/index", "First/index", "Second/index", "Movie/custom", "First/custom", "Second/custom"),
            keys(controller(body = "\$this->viewPath = 'First';\n\$this->viewPath = 'Second';\n\$this->view = 'custom';"))
        )
    }

    fun `test a name with a slash is under the path`() {
        assertEquals(
            setOf("Movie/index", "Shared/index", "Movie/Sub/viewAll", "Shared/Sub/viewAll"),
            keys(controller(body = setPath + "\$this->view = 'Sub/viewAll';"))
        )
    }

    fun `test a name with a slash in a plugin controller is under the path`() {
        assertEquals(
            setOf("Articles/index", "Shared/index", "Sub/viewAll", "Shared/Sub/viewAll"),
            keys(blogController(setPath + "\$this->view = 'Sub/viewAll';"))
        )
    }

    fun `test a name with a slash is at the templates root for a path of the plugin controller's own name`() {
        assertEquals(
            setOf("Articles/index", "Sub/viewAll"),
            keys(blogController("\$this->viewPath = 'Articles';\n\$this->view = 'Sub/viewAll';"))
        )
    }

    fun `test a name with a plugin prefix is under the path in the plugin`() {
        assertEquals(
            setOf("Movie/index", "Shared/index", "Blog.Movie/other", "Blog.Shared/other"),
            keys(controller(body = setPath + "\$this->render('Blog.other');"))
        )
    }

    fun `test a name with a plugin prefix and a slash is under the path in the plugin`() {
        assertEquals(
            setOf("Movie/index", "Shared/index", "Blog.Sub/viewAll", "Blog.Shared/Sub/viewAll"),
            keys(controller(body = setPath + "\$this->render('Blog.Sub/viewAll');"))
        )
    }

    fun `test a name starting with a dot is not under the path`() {
        assertEquals(
            setOf("Movie/index", "Shared/index", "Gadgets/view_all"),
            keys(controller(body = setPath + "\$this->render('../Gadgets/view_all');"))
        )
    }

    fun `test a parent directory in a name is resolved against a nested path`() {
        assertEquals(
            setOf("Movie/index", "Shared/Deep/index", "other", "Shared/other"),
            keys(controller(body = "\$this->viewPath = 'Shared/Deep';\n\$this->render('Sub/../../other');"))
        )
    }

    fun `test each path of a ternary is indexed`() {
        assertEquals(
            setOf("Movie/index", "First/index", "Second/index"),
            keys(controller(body = "\$this->viewPath = \$this->request->is('ajax') ? 'First' : 'Second';"))
        )
    }

    fun `test a compound assignment gives no path`() {
        assertEquals(
            setOf("Movie/index", "Movie/custom"),
            keys(controller(body = "\$this->viewPath .= '/Sub';\n\$this->view = 'custom';"))
        )
    }

    fun `test the path does not move a template named in another action`() {
        assertEquals(
            setOf("Movie/index", "Shared/index", "Movie/other", "Movie/custom"),
            keys(controller(body = setPath, members = "public function other() { \$this->view = 'custom'; }"))
        )
    }

    fun `test a path set in beforeFilter is not read`() {
        assertEquals(
            setOf("Movie/index", "Movie/custom"),
            keys(controller(body = "\$this->view = 'custom';", members = "public function beforeFilter() { $setPath }"))
        )
    }

    // The markers and goto declaration

    fun `test the action's marker goes to its own template under the path`() {
        template("Shared/index")
        template("Movie/index")
        assertEquals(
            setOf("Shared/index.ctp", "Movie/index.ctp"),
            markedTemplates(methodName(controller(body = setPath), "index"))
        )
    }

    fun `test the markers and goto declaration of a view property go under the path before it`() {
        template("Shared/custom")
        val file = controller(body = setPath + "\$this->view = 'custom';")
        assertEquals(listOf("app/View/Shared/custom.ctp"), markerTargets(callMarker(file)))
        assertEquals(setOf("Shared/custom.ctp"), markedTemplates(methodName(file, "index")))
        assertEquals(listOf("app/View/Shared/custom.ctp"), goto(file, "custom"))
    }

    fun `test the markers and goto declaration of a view property go under the path after it`() {
        template("Shared/custom")
        val file = controller(body = "\$this->view = 'custom';\n" + setPath)
        assertEquals(setOf("Shared/custom.ctp"), markedTemplates(methodName(file, "index")))
        assertEquals(listOf("app/View/Shared/custom.ctp"), goto(file, "custom"))
    }

    fun `test the render's marker and goto declaration go under the path before it`() {
        template("Shared/custom")
        val file = controller(body = setPath + "\$this->render('custom');")
        assertEquals(listOf("app/View/Shared/custom.ctp"), markerTargets(callMarker(file)))
        assertEquals(listOf("app/View/Shared/custom.ctp"), goto(file, "custom"))
    }

    fun `test the render's marker and goto declaration do not go under a path after it`() {
        template("Shared/custom")
        val file = controller(body = "\$this->render('custom');\n" + setPath)
        assertEmpty(markerTargets(controllerMarkers(thisOf(file, "render")).single()))
        assertEmpty(goto(file, "custom"))
    }

    fun `test the last path is offered first`() {
        val file = controller(body = "\$this->viewPath = 'First';\n\$this->viewPath = 'Second';\n\$this->view = 'custom';")
        assertEquals(
            listOf("app/View/Second/custom.ctp", "app/View/First/custom.ctp", "app/View/Movie/custom.ctp"),
            markerCreates(callMarker(file))
        )
    }

    fun `test goto declaration in a plugin controller follows the path`() {
        template("Sub/viewAll", directory = blog)
        template("Shared/Sub/viewAll", directory = blog)
        assertEquals(
            listOf("app/Plugin/Blog/View/Shared/Sub/viewAll.ctp", "app/Plugin/Blog/View/Sub/viewAll.ctp"),
            goto(blogController(setPath + "\$this->view = 'Sub/viewAll';"), "Sub/viewAll")
        )
        assertEquals(
            listOf("app/Plugin/Blog/View/Sub/viewAll.ctp"),
            goto(blogController("\$this->viewPath = 'Articles';\n\$this->view = 'Sub/viewAll';"), "Sub/viewAll")
        )
    }

    fun `test goto declaration on a name with a plugin prefix goes under the path in the plugin`() {
        template("Shared/other", directory = blog)
        template("Shared/Sub/viewAll", directory = blog)
        assertEquals(
            listOf("app/Plugin/Blog/View/Shared/other.ctp"),
            goto(controller(body = setPath + "\$this->render('Blog.other');"), "Blog.other")
        )
        assertEquals(
            listOf("app/Plugin/Blog/View/Shared/Sub/viewAll.ctp"),
            goto(controller(body = setPath + "\$this->render('Blog.Sub/viewAll');"), "Blog.Sub/viewAll")
        )
    }

    // From the template

    fun `test the template under the path is linked to the action`() {
        controller(body = "\$this->set('fromAction', 1);\n" + setPath + "\$this->view = 'custom';")
        for (name in listOf("Shared/custom", "Shared/index")) {
            val file = template(name)
            assertEquals(setOf("Controllers: MovieController::index()"), navigation.related(file))
            assertEquals(setOf("fromAction"), viewVariablesOf(file))
        }
    }

    fun `test the template in the controller's directory stays linked to the action`() {
        controller(body = setPath + "\$this->view = 'custom';")
        assertEquals(setOf("app/Controller/MovieController.php"), referringPaths(template("Movie/custom")))
    }

    fun `test a template under the path that the action does not name is not linked to it`() {
        controller(body = "\$this->set('fromAction', 1);\n" + setPath + "\$this->view = 'custom';")
        val file = template("Shared/other")
        assertEmpty(navigation.related(file))
        assertEmpty(viewVariablesOf(file))
    }

    // Data views

    fun `test the data views of a name are after the path`() {
        template("Shared/json/custom")
        for (naming in listOf("\$this->view = 'custom';", "\$this->render('custom');")) {
            val file = controller(body = "\$this->set('fromAction', 1);\n" + setPath + naming)
            assertEquals(listOf("app/View/Shared/json/custom.ctp"), markerTargets(callMarker(file)))
            assertEquals(listOf("app/View/Shared/json/custom.ctp"), goto(file, "custom"))
            val dataView = template("Shared/json/custom")
            assertEquals(setOf("Controllers: MovieController::index()"), navigation.related(dataView))
            assertEquals(setOf("fromAction"), viewVariablesOf(dataView))
        }
    }

    fun `test the data view of the action's own template is after the path`() {
        val file = controller(body = "\$this->set('fromAction', 1);\n" + setPath)
        val dataView = template("Shared/json/index")
        assertEquals(setOf("Shared/json/index.ctp"), markedTemplates(methodName(file, "index")))
        assertEquals(setOf("Controllers: MovieController::index()"), navigation.related(dataView))
        assertEquals(setOf("fromAction"), viewVariablesOf(dataView))
    }
}
