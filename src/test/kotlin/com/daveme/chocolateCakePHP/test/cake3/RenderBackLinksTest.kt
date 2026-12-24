package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.test.ViewNavigation
import com.daveme.chocolateCakePHP.view.template.RenderingControllers
import com.intellij.psi.PsiFile

/**
 * A template that a view file's relative render() reaches is linked back to that view file, and to
 * the controllers and variables behind it.
 */
class RenderBackLinksTest : Cake3BaseTestCase() {

    private val blog = "cake3/plugins/Blog/src/Template"
    private val reports = "\\App\\Controller\\ReportsController"
    private val underShared = "\$this->viewBuilder()->setTemplatePath('Shared');"
    private val underNesting = "\$this->viewBuilder()->setTemplatePath('Nesting');"
    private val navigation by lazy { ViewNavigation(myFixture) }

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake3/src/Controller/AppController.php")
        writeFile("$templatesDirectory/.keep", "")
        writeFile("$blog/.keep", "")
        configurePlugin(CakeThreeAndLaterPluginConfig(pluginName = "Blog", namespace = "\\Blog", pluginPath = "plugins/Blog"))
    }

    private fun blogController(name: String, body: String): PsiFile =
        controller(name, body = body, namespace = "Blog\\Controller", directory = "cake3/plugins/Blog/src/Controller")

    private fun path(template: String, directory: String = templatesDirectory): String =
        fixturePath("$directory/$template.$templateExtension")

    private fun controllers(file: PsiFile): List<String> = RenderingControllers.of(project, viewFile(file))

    private fun caller(path: String, name: String, directory: String = templatesDirectory): PsiFile =
        template(path, "\$this->set('fromCaller', 1);\necho \$this->render('$name');", directory)

    private fun assertLinked(reached: PsiFile, caller: String, controller: String, vararg variables: String) {
        assertEquals(setOf(caller), referringPaths(reached))
        assertEquals(listOf(controller), controllers(reached))
        assertEquals(variables.toSet(), viewVariablesOf(reached))
    }

    private fun assertNotLinked(file: PsiFile) {
        assertEmpty(referringPaths(file))
        assertEmpty(controllers(file))
        assertEmpty(viewVariablesOf(file))
    }

    // Each kind of caller

    fun `test a plugin's template at the templates root is linked to a plugin's caller`() {
        blogController("Articles", "\$this->set('fromAction', 1);")
        caller("Articles/index", "Sub/viewAll", blog)
        assertLinked(template("Sub/viewAll", directory = blog), path("Articles/index", blog),
            "\\Blog\\Controller\\ArticlesController", "fromAction", "fromCaller")
    }

    fun `test a plugin's template at the templates root is linked to an app's caller`() {
        controller("Reports", body = "\$this->set('fromAction', 1);")
        caller("Reports/index", "Blog.Sub/viewAll")
        assertLinked(template("Sub/viewAll", directory = blog), path("Reports/index"), reports, "fromAction", "fromCaller")
    }

    fun `test each target of a caller two controllers render is linked to its own controller`() {
        controller("Joint", body = "\$this->set('fromApp', 1);")
        blogController("Joint", "\$this->set('fromPlugin', 1);")
        caller("Joint/index", "Sub/viewAll")
        val inApp = template("Joint/Sub/viewAll")
        val inPlugin = template("Sub/viewAll", directory = blog)
        assertLinked(inApp, path("Joint/index"), "\\App\\Controller\\JointController", "fromApp", "fromCaller")
        assertLinked(inPlugin, path("Joint/index"), "\\Blog\\Controller\\JointController", "fromPlugin", "fromCaller")
    }

    fun `test a plugin's template is linked to the app's override of its caller`() {
        blogController("Articles", "\$this->set('fromAction', 1);")
        caller("Plugin/Blog/Articles/index", "other")
        assertLinked(template("Articles/other", directory = blog), path("Plugin/Blog/Articles/index"),
            "\\Blog\\Controller\\ArticlesController", "fromAction", "fromCaller")
    }

    fun `test a template is linked to a caller outside the controller's directory`() {
        controller("Reports", body = "\$this->set('fromAction', 1);\n\$this->render('/Shared/outer');")
        caller("Shared/outer", "other")
        val reached = template("Reports/other")
        assertLinked(reached, path("Shared/outer"), reports, "fromAction", "fromCaller")
        assertEquals("outer.ctp", navigation.toggle(reached).openedFile)
        assertNotLinked(template("Shared/other"))
    }

    fun `test a template is linked to an element that renders it`() {
        controller("Reports", body = "\$this->set('fromAction', 1);")
        template("Reports/index", "echo \$this->element('box');")
        caller("Element/box", "other")
        assertLinked(template("Reports/other"), path("Element/box"), reports, "fromAction", "fromCaller")
        assertNotLinked(template("Element/other"))
    }

    fun `test two templates that render each other keep their controller`() {
        controller("Reports", body = "\$this->set('fromAction', 1);")
        template("Reports/index", "echo \$this->render('other');")
        val other = template("Reports/other", "echo \$this->render('index');")
        assertEquals(listOf(reports), controllers(other))
        assertEquals(setOf("fromAction"), viewVariablesOf(other))
    }

    // The template path

    fun `test a literal template path decides which template is linked`() {
        controller("Reports", body = "$underShared \$this->set('fromAction', 1);\n\$this->render('/Nesting/outer');")
        caller("Nesting/outer", "other")
        assertLinked(template("Shared/other"), path("Nesting/outer"), reports, "fromAction", "fromCaller")
        assertNotLinked(template("Nesting/other"))
        assertNotLinked(template("Reports/other"))
    }

    fun `test each action gives its variables to the template under its own path`() {
        controller("Reports", members = """
            public function one() { $underShared ${'$'}this->set('fromOne', 1); ${'$'}this->render('/Shared/summary'); }
            public function two() { $underNesting ${'$'}this->set('fromTwo', 2); ${'$'}this->render('/Shared/summary'); }
        """)
        template("Shared/summary", "echo \$this->render('other');")
        assertEquals(setOf("fromOne"), viewVariablesOf(template("Shared/other")))
        assertEquals(setOf("fromTwo"), viewVariablesOf(template("Nesting/other")))
    }

    fun `test a path set in beforeFilter links the template under it`() {
        controller("Reports", members = """
            public function beforeFilter(${'$'}event) { $underShared }
            public function index() { ${'$'}this->set('fromAction', 1); ${'$'}this->render('/Nesting/outer'); }
        """)
        caller("Nesting/outer", "other")
        val reached = template("Shared/other")
        assertLinked(reached, path("Nesting/outer"), reports, "fromAction", "fromCaller")
        assertEquals("outer.ctp", navigation.toggle(reached).openedFile)
        assertNotLinked(template("Nesting/other"))
    }

    fun `test a path that can't be read gives variables only beside the caller`() {
        controller("Reports", members = """
            public function index(${'$'}path) {
                ${'$'}this->viewBuilder()->setTemplatePath(${'$'}path);
                ${'$'}this->set('fromAction', 1);
                ${'$'}this->render('/Shared/outer');
            }
        """)
        caller("Shared/outer", "other")
        val beside = template("Shared/other")
        assertEquals(setOf("fromAction", "fromCaller"), viewVariablesOf(beside))
        assertEmpty(controllers(beside))
        assertNotLinked(template("Reports/other"))
        assertNotLinked(template("Nesting/other"))
    }

    // The limit of the variable walk

    fun `test callers that do not reach the template leave the real one its variables`() {
        for (number in 10..29) {
            controller("Decoy$number", body = "\$this->render('/Reports/decoy$number');")
            caller("Reports/decoy$number", "other")
        }
        controller("Reports", body = "\$this->set('fromAction', 1);\n\$this->render('/Zone/outer');")
        template("Zone/outer", "\$this->set('fromReal', 1);\necho \$this->render('other');")
        assertEquals(setOf("fromAction", "fromReal"), viewVariablesOf(template("Reports/other")))
    }

    fun `test many callers that do not reach the template leave the real one linked`() {
        for (number in 100..349) {
            template("Decoys/decoy$number", "echo \$this->render('other');")
        }
        controller("Reports", body = "\$this->set('fromAction', 1);\n\$this->render('/Zone/outer');")
        caller("Zone/outer", "other")
        assertLinked(template("Reports/other"), path("Zone/outer"), reports, "fromAction", "fromCaller")
    }

    private fun addDecoys() {
        for (number in 10..29) {
            template("Decoys/decoy$number", "echo \$this->render('other');")
        }
    }

    fun `test a caller beside the template is kept past the limit on relative renders`() {
        addDecoys()
        controller("Reports", body = "echo 1;")
        caller("Reports/index", "other")
        val reached = viewFile(template("Reports/other"))
        assertEquals(listOf(reports), RenderingControllers.find(project, reached, maxRelativeRenders = 3).map { it.fqn })
    }

    fun `test the search opens no more callers than the limit on relative renders`() {
        addDecoys()
        val reached = viewFile(template("Reports/other"))
        val parsed = filesParsedBy { RenderingControllers.find(project, reached, maxRelativeRenders = 3) }
        assertEquals(3, parsed.count { "/Decoys/" in it })
    }

    fun `test callers that do not reach the template are not opened for its links and variables`() {
        addDecoys()
        controller("Reports", body = "\$this->render('/Zone/outer');")
        caller("Zone/outer", "other")
        val reached = template("Reports/other")
        val parsed = filesParsedBy {
            assertEquals(setOf(path("Zone/outer")), referringPaths(reached))
            assertEquals(setOf("fromCaller"), viewVariablesOf(reached))
        }
        assertEmpty(parsed.filter { "/Decoys/" in it })
    }

    // Names with a parent directory

    fun `test a name with a parent directory is linked from the data view that reaches it`() {
        controller("Movie", body = "\$this->set('fromAction', 1);")
        caller("Movie/json/index", "Blog.../Gadgets/view_all")
        assertLinked(template("Gadgets/view_all", directory = blog), path("Movie/json/index"),
            "\\App\\Controller\\MovieController", "fromAction", "fromCaller")
        assertNotLinked(template("Movie/Gadgets/view_all", directory = blog))
    }

    fun `test a name above the templates directory is not linked`() {
        controller("Movie", body = "\$this->set('fromAction', 1);")
        caller("Movie/index", "Blog.../Gadgets/view_all")
        assertNotLinked(template("Gadgets/view_all", directory = blog))
    }

    fun `test a name with a parent directory is linked to the template beside the directory`() {
        controller("Movie", body = "\$this->set('fromAction', 1);")
        caller("Movie/index", "../Gadgets/view_all")
        assertLinked(template("Gadgets/view_all"), path("Movie/index"), "\\App\\Controller\\MovieController", "fromAction", "fromCaller")
        assertNotLinked(template("Reports/Gadgets/view_all"))
    }
}
