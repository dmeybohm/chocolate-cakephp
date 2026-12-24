package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.core.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.test.ViewNavigation
import com.daveme.chocolateCakePHP.view.template.RenderingControllers
import com.intellij.psi.PsiFile

/**
 * A template that a view file's relative render() reaches is linked back to that view file, and to
 * the controllers and variables behind it.
 */
class RenderBackLinksTest : Cake2BaseTestCase() {

    private val blog = "cake2/app/Plugin/Blog/View"
    private val reports = "\\ReportsController"
    private val underShared = "\$this->viewPath = 'Shared';"
    private val underNesting = "\$this->viewPath = 'Nesting';"
    private val navigation by lazy { ViewNavigation(myFixture) }

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake2/app/Controller/AppController.php")
        writeFile("$templatesDirectory/.keep", "")
        writeFile("$blog/.keep", "")
        configurePlugin(CakeTwoPluginConfig(pluginName = "Blog", pluginPath = "app/Plugin/Blog"))
    }

    private fun blogController(name: String, body: String): PsiFile =
        controller(name, body = body, directory = "cake2/app/Plugin/Blog/Controller")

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
            "\\ArticlesController", "fromAction", "fromCaller")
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
        assertLinked(inApp, path("Joint/index"), "\\JointController", "fromApp", "fromCaller")
        assertLinked(inPlugin, path("Joint/index"), "\\JointController", "fromPlugin", "fromCaller")
    }

    fun `test a plugin's template is linked to the app's override of its caller`() {
        blogController("Articles", "\$this->set('fromAction', 1);")
        caller("Plugin/Blog/Articles/index", "other")
        assertLinked(template("Articles/other", directory = blog), path("Plugin/Blog/Articles/index"),
            "\\ArticlesController", "fromAction", "fromCaller")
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
        caller("Elements/box", "other")
        assertLinked(template("Reports/other"), path("Elements/box"), reports, "fromAction", "fromCaller")
        assertNotLinked(template("Elements/other"))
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
            public function beforeFilter() { $underShared }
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
                ${'$'}this->viewPath = ${'$'}path;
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

    fun `test a name that starts with a dot is linked from the templates root`() {
        controller("Movie", body = "\$this->set('fromAction', 1);")
        caller("Movie/index", "../Gadgets/view_all")
        assertLinked(template("Gadgets/view_all"), path("Movie/index"), "\\MovieController", "fromAction", "fromCaller")
    }

}
