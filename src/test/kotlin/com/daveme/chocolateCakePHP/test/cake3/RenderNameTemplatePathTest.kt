package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.test.ViewNavigation
import com.daveme.chocolateCakePHP.view.template.MissingViewFileInspection
import com.daveme.chocolateCakePHP.view.template.RenderingControllers
import com.daveme.chocolateCakePHP.view.template.TemplateGotoDeclarationHandler
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.psi.PsiFile

/**
 * A view file's relative render() is under the template path of the controller rendering it.
 */
class RenderNameTemplatePathTest : Cake3BaseTestCase() {

    private val blog = "cake3/plugins/Blog/src/Template"
    private val reports = "\\App\\Controller\\ReportsController"
    private val renderOther = "echo \$this->render('other');"
    private val renderOuter = "\$this->render('/Shared/outer');"
    private val underShared = "\$this->viewBuilder()->setTemplatePath('Shared');"
    private val underNesting = "\$this->viewBuilder()->setTemplatePath('Nesting');"
    private val navigation by lazy { ViewNavigation(myFixture) }

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake3/src/Controller/AppController.php")
        writeFile("$templatesDirectory/.keep", "")
        writeFile("$blog/.keep", "")
        configurePlugin(CakeThreeAndLaterPluginConfig(pluginName = "Blog", namespace = "\\Blog", pluginPath = "plugins/Blog"))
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
        val box = template("Element/box", renderOther)
        assertEquals(listOf(path("Reports/other")), goto(box))
        assertEmpty(warned(box))
    }

    fun `test a name in an element nothing renders is looked for nowhere`() {
        template("Element/other")
        val box = template("Element/box", renderOther)
        assertEmpty(goto(box))
        assertEmpty(warned(box))
    }

    fun `test a name in a cell's template is in the directory of the cell`() {
        controller("Reports", members = "public function index() {}")
        cell("Lamp", "public function display() {}")
        template("Reports/index", "echo \$this->cell('Lamp');")
        template("Reports/other")
        template("Cell/Lamp/other")
        assertEquals(listOf(path("Cell/Lamp/other")), goto(template("Cell/Lamp/display", renderOther)))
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
        val outer = outerRenderedBy("public function index(\$path) { \$this->viewBuilder()->setTemplatePath(\$path); $renderOuter }")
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
            public function show(${'$'}path) { ${'$'}this->viewBuilder()->setTemplatePath(${'$'}path); $renderOuter }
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
            namespace = "Blog\\Controller", directory = "cake3/plugins/Blog/src/Controller")
    }

    fun `test a name above the plugin's templates directory by the root rule is looked for nowhere`() {
        nesting("Deep/Shared/outer")
        template("Deep/Gadgets/view_all", directory = blog)
        template("Gadgets/view_all", directory = blog)
        val outer = template("Deep/Shared/outer", "echo \$this->render('Blog.../Gadgets/view_all');", directory = blog)
        assertEmpty(goto(outer, "Blog.../Gadgets/view_all"))
    }

    fun `test a name with a slash is at the plugin's templates root whatever directory the caller is in`() {
        nesting("Deep/Shared/outer")
        template("Deep/Shared/Sub/viewAll", directory = blog)
        val reached = template("Sub/viewAll", directory = blog)
        val outer = template("Deep/Shared/outer", "echo \$this->render('Blog.Sub/viewAll');", directory = blog)
        assertEquals(listOf(blogPath("Sub/viewAll")), goto(outer, "Blog.Sub/viewAll"))
        assertEquals(listOf("\\Blog\\Controller\\NestingController"), controllers(reached))
    }

    fun `test a name with a slash is under the path of a prefixed controller`() {
        controller("Nesting", members = "public function index() { \$this->render('/Nesting/index'); }",
            namespace = "Blog\\Controller\\Admin", directory = "cake3/plugins/Blog/src/Controller/Admin",
            parent = "\\App\\Controller\\AppController")
        val decoy = template("Sub/viewAll", directory = blog)
        template("Admin/Nesting/Sub/viewAll", directory = blog)
        val index = template("Nesting/index", "echo \$this->render('Blog.Sub/viewAll');", directory = blog)
        assertEquals(listOf(blogPath("Admin/Nesting/Sub/viewAll")), goto(index, "Blog.Sub/viewAll"))
        assertEmpty(controllers(decoy))
    }

    // Paths set for the whole class

    fun `test a path set in initialize applies to every action`() {
        val outer = outerRenderedBy("public function initialize() { $underNesting }\npublic function index() { $renderOuter }")
        assertEmpty(controllers(template("Shared/other")))
        assertEmpty(viewVariablesOf(template("Shared/other")))
        assertLooksIn("Nesting", outer)
    }

    fun `test a path set in beforeFilter applies to every action`() {
        assertLooksIn("Nesting", outerRenderedBy("""
            public function beforeFilter(${'$'}event) { $underNesting }
            public function index() { $renderOuter }
        """))
    }

    fun `test the inspection follows the path of the class`() {
        template("Shared/other")
        assertEquals(
            listOf("View file 'Nesting/other.ctp' not found"),
            warned(outerRenderedBy("public function initialize() { $underNesting }\npublic function index() { $renderOuter }"))
        )
    }

    fun `test beforeFilter wins over initialize`() {
        assertLooksIn("Nesting", outerRenderedBy("""
            public function beforeFilter(${'$'}event) { $underNesting }
            public function initialize() { ${'$'}this->viewBuilder()->setTemplatePath('Gadgets'); }
            public function index() { $renderOuter }
        """))
    }

    fun `test the action wins over beforeFilter`() {
        assertLooksIn("Nesting", outerRenderedBy("""
            public function beforeFilter(${'$'}event) { ${'$'}this->viewBuilder()->setTemplatePath('Gadgets'); }
            public function index() { $underNesting $renderOuter }
        """))
    }

    private fun parentSets(path: String) {
        sourceClass("Controller/BaseController",
            "public function initialize() { \$this->viewBuilder()->setTemplatePath('$path'); }", "AppController")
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
        assertLooksIn("Reports", childRenders("public function initialize() {}"))
    }

    fun `test a hook that calls the parent's has its path`() {
        parentSets("Gadgets")
        assertLooksIn("Gadgets", childRenders("public function initialize() { parent::initialize(); }"))
    }

    fun `test a path set before the parent's hook is called is replaced`() {
        parentSets("Gadgets")
        assertLooksIn("Gadgets", childRenders("public function initialize() { $underNesting parent::initialize(); }"))
    }

    fun `test a path set after the parent's hook is called wins`() {
        parentSets("Gadgets")
        assertLooksIn("Nesting", childRenders("public function initialize() { parent::initialize(); $underNesting }"))
    }

    fun `test a hook whose path can't be read gives no target`() {
        assertLooksNowhere(outerRenderedBy("""
            public function beforeFilter(${'$'}event) { ${'$'}this->viewBuilder()->setTemplatePath(${'$'}this->path()); }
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
            public function initialize() { if (${'$'}this->ajax) { $underNesting } }
            public function index() { $renderOuter }
        """))
    }

    fun `test a path set in a branch of a hook does not move the action's own template`() {
        controller("Reports", members = """
            public function initialize() { if (${'$'}this->ajax) { $underNesting } }
            public function index() {}
        """)
        template("Nesting/other")
        template("Reports/other")
        assertEquals(listOf(path("Reports/other")), goto(template("Reports/index", renderOther)))
    }

    fun `test a path set in a branch of a hook leaves the one of the hook before it possible`() {
        assertLooksInBoth("Nesting", "Shared", outerRenderedBy("""
            public function initialize() { $underShared }
            public function beforeFilter(${'$'}event) { if (${'$'}this->ajax) { $underNesting } }
            public function index() { $renderOuter }
        """))
    }

    fun `test a path set in a branch of the action leaves the one of the hook possible`() {
        assertLooksInBoth("Nesting", "Shared", outerRenderedBy("""
            public function initialize() { $underShared }
            public function index() { if (${'$'}this->ajax) { $underNesting } $renderOuter }
        """))
    }

    fun `test a parent's hook called in a branch leaves the controller directory possible`() {
        parentSets("Nesting")
        assertLooksInBoth("Nesting", "Reports",
            childRenders("public function initialize() { if (\$this->ajax) { parent::initialize(); } }"))
    }

    fun `test a path set in beforeRender gives no target`() {
        assertLooksNowhere(outerRenderedBy("""
            public function beforeRender(${'$'}event) { $underNesting }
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

    fun `test a setter of a new object is not the view's`() {
        assertSetterIsIgnored("\$mailer = new \\Acme\\Mailer(); \$mailer->setTemplatePath('mail');")
    }

    fun `test a setter of a parameter of another class is not the view's`() {
        assertSetterIsIgnored("\$typed->setTemplatePath('mail');")
    }

    fun `test a setter of another object's view builder is not the view's`() {
        assertSetterIsIgnored("\$typed->viewBuilder()->setTemplatePath('mail');")
    }

    fun `test a setter of a property's view builder is not the view's`() {
        assertSetterIsIgnored("\$this->mailer->viewBuilder()->setTemplatePath('mail');")
    }

    fun `test a setter of another object's view builder in a variable is not the view's`() {
        assertSetterIsIgnored("\$builder = \$typed->viewBuilder(); \$builder->setTemplatePath('mail');")
    }

    fun `test a viewPath of another object is not the controller's`() {
        assertSetterIsIgnored("\$typed->viewPath = 'mail';")
    }

    fun `test a setter of the view builder in a variable gives no target`() {
        assertLooksNowhere(outerRenderedBy("""
            private function move() { ${'$'}builder = ${'$'}this->viewBuilder(); ${'$'}builder->setTemplatePath('Nesting'); }
            public function index() { $renderOuter }
        """))
    }

    fun `test a setter of an object of no known class gives no target`() {
        assertLooksNowhere(outerRenderedBy("""
            private function move(${'$'}builder) { ${'$'}builder->setTemplatePath('Nesting'); }
            public function index() { $renderOuter }
        """))
    }

    // Data views

    fun `test a name in a data view is in the subdirectory under the path`() {
        controller("Reports", members = "public function index() { $underNesting $renderOuter }")
        template("Nesting/json/other")
        assertEquals(listOf(path("Nesting/json/other")), goto(template("Shared/json/outer", renderOther)))
    }

    // The older setter

    private val underGadgets = "\$this->viewBuilder()->templatePath('Gadgets');"

    fun `test every reader follows the older templatePath setter`() {
        controller("Reports", members = "public function summary() { \$this->viewBuilder()->templatePath('Shared'); }")
        val summary = template("Shared/summary", renderOther)
        val other = template("Shared/other")
        assertEquals(listOf(path("Shared/other")), goto(summary))
        assertEquals(listOf(reports), controllers(other))
        assertEquals(setOf("Views: summary.ctp"), navigation.related(other))
        assertEquals("summary.ctp", navigation.toggle(other).openedFile)
    }

    fun `test a render in the controller is under the older setter's path`() {
        val reached = template("Gadgets/view_all")
        val file = controller("Reports", body = "$underGadgets \$this->render('view_all');")
        assertEquals(listOf(path("Gadgets/view_all")), goto(file, "view_all"))
        assertEmpty(warned(file))
        assertEquals(listOf(reports), controllers(reached))
    }

    fun `test the inspection reports a missing template under the older setter's path`() {
        assertEquals(
            listOf("View file 'Gadgets/view_all.ctp' not found"),
            warned(controller("Reports", body = "$underGadgets \$this->render('view_all');"))
        )
    }

    fun `test the default template is under the older setter's path`() {
        val file = controller("Reports", body = underGadgets)
        val index = template("Gadgets/index")
        assertEquals(listOf(path("Gadgets/index")), markerTargets(methodMarker(file)))
        assertEquals(listOf(reports), controllers(index))
        assertEquals(listOf("/Gadgets/index.ctp"), navigation.toggledTemplates(
            controller("Reports", body = "<caret>$underGadgets"), templatesDirectory))
    }

    fun `test the older setter's path goes to the template chained after it`() {
        template("Gadgets/view_all")
        val file = controller("Reports", body = "\$this->viewBuilder()->templatePath('Gadgets')->setTemplate('view_all');")
        assertEquals(listOf(path("Gadgets/view_all")), goto(file, "Gadgets"))
    }

    fun `test a viewPath assignment gives no target`() {
        assertLooksNowhere(outerRenderedBy("public function index() { \$this->viewPath = 'Nesting'; $renderOuter }"))
    }
}
