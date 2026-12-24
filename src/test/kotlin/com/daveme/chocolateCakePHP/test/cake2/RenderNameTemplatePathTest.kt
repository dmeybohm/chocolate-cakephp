package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.core.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.test.ViewNavigation
import com.daveme.chocolateCakePHP.view.template.MissingViewFileInspection
import com.daveme.chocolateCakePHP.view.template.RenderingControllers
import com.daveme.chocolateCakePHP.view.template.TemplateGotoDeclarationHandler
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.psi.PsiFile

/**
 * A view file's relative render() is under the template path of the controller rendering it.
 */
class RenderNameTemplatePathTest : Cake2BaseTestCase() {

    private val blog = "cake2/app/Plugin/Blog/View"
    private val reports = "\\ReportsController"
    private val renderOther = "echo \$this->render('other');"
    private val renderOuter = "\$this->render('/Shared/outer');"
    private val underShared = "\$this->viewPath = 'Shared';"
    private val underNesting = "\$this->viewPath = 'Nesting';"
    private val navigation by lazy { ViewNavigation(myFixture) }

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake2/app/Controller/AppController.php")
        writeFile("$templatesDirectory/.keep", "")
        writeFile("$blog/.keep", "")
        configurePlugin(CakeTwoPluginConfig(pluginName = "Blog", pluginPath = "app/Plugin/Blog"))
        myFixture.enableInspections(MissingViewFileInspection())
    }

    private fun path(template: String): String = fixturePath("$templatesDirectory/$template.$templateExtension")

    private fun blogPath(template: String): String = fixturePath("$blog/$template.$templateExtension")

    private fun goto(file: PsiFile, name: String = "other") = gotoPathsAt(TemplateGotoDeclarationHandler(), file, name)

    private fun warned(file: PsiFile) = highlights(file, HighlightSeverity.WEAK_WARNING, "View file").map { it.second }

    private fun controllers(file: PsiFile): List<String> = RenderingControllers.of(project, viewFile(file))

    private fun outerRenderedBy(members: String): PsiFile {
        controller("Reports", members = members)
        return template("Shared/outer", renderOther)
    }

    private fun assertLooksIn(directory: String, outer: PsiFile) {
        listOf("Shared", "Nesting", "Gadgets", "Reports").forEach { template("$it/other") }
        assertEquals(listOf(path("$directory/other")), goto(outer))
    }

    private fun assertLooksNowhere(outer: PsiFile) {
        listOf("Shared", "Nesting", "Gadgets", "Reports").forEach { template("$it/other") }
        assertEmpty(goto(outer))
        assertEmpty(warned(outer))
    }

    // The directory of the controller

    fun `test a name in a template outside the controller directory is in the controller directory`() {
        assertLooksIn("Reports", outerRenderedBy("public function index() { $renderOuter }"))
    }

    fun `test the inspection finds the template in the controller directory`() {
        template("Reports/other")
        assertEmpty(warned(outerRenderedBy("public function index() { $renderOuter }")))
    }

    fun `test the inspection reports the template of the calling file's directory as missing`() {
        template("Shared/other")
        assertEquals(
            listOf("View file 'Reports/other.ctp' not found"),
            warned(outerRenderedBy("public function index() { $renderOuter }"))
        )
    }

    fun `test a name in an element is in the controller directory`() {
        controller("Reports", members = "public function index() {}")
        template("Reports/index", "echo \$this->element('box');")
        template("Reports/other")
        val box = template("Elements/box", renderOther)
        assertEquals(listOf(path("Reports/other")), goto(box))
        assertEmpty(warned(box))
    }

    fun `test a name in an element nothing renders is looked for nowhere`() {
        template("Elements/other")
        val box = template("Elements/box", renderOther)
        assertEmpty(goto(box))
        assertEmpty(warned(box))
    }

    // A literal template path

    fun `test every reader follows a literal template path`() {
        controller("Reports", members = "public function summary() { $underShared \$this->set('total', 42); }")
        template("Shared/summary", renderOther)
        val other = template("Shared/other")
        assertEquals(listOf(reports), controllers(other))
        assertEquals(setOf("Views: summary.ctp"), navigation.related(other))
        assertEquals("summary.ctp", navigation.toggle(other).openedFile)
        assertEquals(setOf("total"), viewVariablesOf(other))
    }

    fun `test a path that can't be read gives no controller`() {
        val outer = outerRenderedBy("public function index(\$path) { \$this->viewPath = \$path; $renderOuter }")
        assertEmpty(controllers(template("Shared/other")))
        assertLooksNowhere(outer)
    }

    fun `test an action's own template is under the class's directory when the path is set in a branch`() {
        controller("Reports", members = "public function index(\$ajax) { if (\$ajax) { $underShared } }")
        template("Shared/index", renderOther)
        template("Reports/other")
        template("Shared/other")
        assertEquals(listOf(path("Reports/other")), goto(template("Reports/index", renderOther)))
        assertEquals(listOf(path("Shared/other")), goto(template("Shared/index", renderOther)))
    }

    fun `test nothing is reported when another action's path can't be read`() {
        assertEmpty(warned(outerRenderedBy("""
            public function index() { $renderOuter }
            public function show(${'$'}path) { ${'$'}this->viewPath = ${'$'}path; $renderOuter }
        """)))
    }

    // The path stays with the action

    private fun twoActions(): PsiFile = controller("Reports", members = """
        public function one() { $underShared ${'$'}this->set('fromOne', 1); ${'$'}this->render('/Shared/summary'); }
        public function two() { $underNesting ${'$'}this->set('fromTwo', 2); ${'$'}this->render('/Shared/summary'); }
    """)

    fun `test two actions under different paths each look in their own`() {
        twoActions()
        template("Shared/other")
        template("Nesting/other")
        val summary = template("Shared/summary", renderOther)
        assertEquals(setOf(path("Shared/other"), path("Nesting/other")), goto(summary).toSet())
    }

    fun `test a template gets the variables of the action whose path reaches it`() {
        twoActions()
        template("Shared/summary", renderOther)
        val other = template("Shared/other")
        assertEquals(setOf("fromOne"), viewVariablesOf(other))
        assertEquals(listOf(reports), controllers(other))
    }

    // The root rule

    private fun nesting(caller: String) {
        controller("Nesting", members = "public function index() { \$this->render('/$caller'); }",
            directory = "cake2/app/Plugin/Blog/Controller")
    }

    fun `test a name with a slash is at the plugin's templates root whatever directory the caller is in`() {
        nesting("Deep/Shared/outer")
        template("Deep/Shared/Sub/viewAll", directory = blog)
        val reached = template("Sub/viewAll", directory = blog)
        val outer = template("Deep/Shared/outer", "echo \$this->render('Blog.Sub/viewAll');", directory = blog)
        assertEquals(listOf(blogPath("Sub/viewAll")), goto(outer, "Blog.Sub/viewAll"))
        assertEquals(listOf("\\NestingController"), controllers(reached))
    }

    // Paths set for the whole class

    fun `test a path set in beforeFilter applies to every action`() {
        assertLooksIn("Nesting", outerRenderedBy("""
            public function beforeFilter() { $underNesting }
            public function index() { $renderOuter }
        """))
    }

    fun `test the inspection follows the path of the class`() {
        template("Shared/other")
        assertEquals(
            listOf("View file 'Nesting/other.ctp' not found"),
            warned(outerRenderedBy("public function beforeFilter() { $underNesting }\npublic function index() { $renderOuter }"))
        )
    }

    fun `test the action wins over beforeFilter`() {
        assertLooksIn("Nesting", outerRenderedBy("""
            public function beforeFilter() { ${'$'}this->viewPath = 'Gadgets'; }
            public function index() { $underNesting $renderOuter }
        """))
    }

    private fun parentSets(path: String) {
        sourceClass("Controller/BaseController",
            "public function beforeFilter() { \$this->viewPath = '$path'; }", "AppController")
    }

    private fun childRenders(members: String): PsiFile {
        controller("Reports", members = "$members\npublic function index() { $renderOuter }", parent = "BaseController")
        return template("Shared/outer", renderOther)
    }

    fun `test a hook the class inherits sets the path`() {
        parentSets("Gadgets")
        assertLooksIn("Gadgets", childRenders(""))
    }

    fun `test a hook that does not call the parent's leaves its path out`() {
        parentSets("Gadgets")
        assertLooksIn("Reports", childRenders("public function beforeFilter() {}"))
    }

    fun `test a hook that calls the parent's has its path`() {
        parentSets("Gadgets")
        assertLooksIn("Gadgets", childRenders("public function beforeFilter() { parent::beforeFilter(); }"))
    }

    fun `test a path set before the parent's hook is called is replaced`() {
        parentSets("Gadgets")
        assertLooksIn("Gadgets", childRenders("public function beforeFilter() { $underNesting parent::beforeFilter(); }"))
    }

    fun `test a path set after the parent's hook is called wins`() {
        parentSets("Gadgets")
        assertLooksIn("Nesting", childRenders("public function beforeFilter() { parent::beforeFilter(); $underNesting }"))
    }

    fun `test a hook whose path can't be read gives no target`() {
        assertLooksNowhere(outerRenderedBy("""
            public function beforeFilter() { ${'$'}this->viewPath = ${'$'}this->path(); }
            public function index() { $renderOuter }
        """))
    }

    private fun assertLooksInBoth(first: String, second: String, outer: PsiFile) {
        template("Gadgets/other")
        assertEquals(1, warned(outer).size)
        template("$second/other")
        assertEmpty(warned(outer))
        template("$first/other")
        assertEquals(setOf(path("$first/other"), path("$second/other")), goto(outer).toSet())
    }

    fun `test a path set in a branch of a hook leaves the controller directory possible`() {
        assertLooksInBoth("Nesting", "Reports", outerRenderedBy("""
            public function beforeFilter() { if (${'$'}this->ajax) { $underNesting } }
            public function index() { $renderOuter }
        """))
    }

    fun `test a path set in a branch of a hook does not move the action's own template`() {
        controller("Reports", members = """
            public function beforeFilter() { if (${'$'}this->ajax) { $underNesting } }
            public function index() {}
        """)
        template("Nesting/other")
        template("Reports/other")
        assertEquals(listOf(path("Reports/other")), goto(template("Reports/index", renderOther)))
    }

    fun `test a path set in a branch of the action leaves the one of the hook possible`() {
        assertLooksInBoth("Nesting", "Shared", outerRenderedBy("""
            public function beforeFilter() { $underShared }
            public function index() { if (${'$'}this->ajax) { $underNesting } $renderOuter }
        """))
    }

    fun `test a parent's hook called in a branch leaves the controller directory possible`() {
        parentSets("Nesting")
        assertLooksInBoth("Nesting", "Reports",
            childRenders("public function beforeFilter() { if (\$this->ajax) { parent::beforeFilter(); } }"))
    }

    fun `test a path set in beforeRender gives no target`() {
        assertLooksNowhere(outerRenderedBy("""
            public function beforeRender() { $underNesting }
            public function index() { $renderOuter }
        """))
    }

    fun `test a path set in a private method gives no target`() {
        assertLooksNowhere(outerRenderedBy("""
            private function move() { $underNesting }
            public function index() { ${'$'}this->move(); $renderOuter }
        """))
    }

    fun `test a render in a private method gives no target when an action sets a path`() {
        assertLooksNowhere(outerRenderedBy("""
            private function show() { $renderOuter }
            public function index() { $underNesting ${'$'}this->show(); }
        """))
    }

    // Setters of other objects

    private fun assertSetterIsIgnored(statements: String) {
        assertLooksIn("Reports", outerRenderedBy("""
            private function send(\Acme\Mailer ${'$'}typed) { $statements }
            public function index() { $renderOuter }
        """))
    }

    fun `test a viewPath of another object is not the controller's`() {
        assertSetterIsIgnored("\$typed->viewPath = 'mail';")
    }

    // Data views

    fun `test a name in a data view is in the subdirectory under the path`() {
        controller("Reports", members = "public function index() { $underNesting $renderOuter }")
        template("Nesting/json/other")
        assertEquals(listOf(path("Nesting/json/other")), goto(template("Shared/json/outer", renderOther)))
    }

    // The property

    fun `test a declared property applies to every action`() {
        assertLooksIn("Nesting", outerRenderedBy("public \$viewPath = 'Nesting';\npublic function index() { $renderOuter }"))
    }

    fun `test a property declared with no path leaves the controller directory`() {
        assertLooksIn("Reports", outerRenderedBy("public \$viewPath = null;\npublic function index() { $renderOuter }"))
    }

    fun `test beforeFilter wins over the declared property`() {
        assertLooksIn("Nesting", outerRenderedBy("""
            public function beforeFilter() { $underNesting }
            public ${'$'}viewPath = 'Gadgets';
            public function index() { $renderOuter }
        """))
    }

    fun `test the action wins over the declared property`() {
        assertLooksIn("Nesting", outerRenderedBy("public \$viewPath = 'Gadgets';\npublic function index() { $underNesting $renderOuter }"))
    }

    fun `test a property the parent declares applies`() {
        sourceClass("Controller/BaseController", "public \$viewPath = 'Gadgets';", "AppController")
        assertLooksIn("Gadgets", childRenders(""))
    }

    fun `test the parent's hook wins over a property the child declares`() {
        parentSets("Gadgets")
        assertLooksIn("Gadgets", childRenders("public \$viewPath = 'Nesting';"))
    }
}
