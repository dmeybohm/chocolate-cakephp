package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.CakeThreePluginConfig
import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.view.ElementToUsagesGotoRelatedProvider
import com.daveme.chocolateCakePHP.view.ViewToControllerGotoRelatedProvider
import com.daveme.chocolateCakePHP.view.directReferencesTo
import com.daveme.chocolateCakePHP.view.viewFileOf
import com.daveme.chocolateCakePHP.view.viewvariableindex.ViewVariableIndexService
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.Variable

class PluginAwareViewKeysTest : Cake5BaseTestCase() {

    override val controllerParent = "\\Cake\\Controller\\Controller"

    private val blog = "cake5/plugins/Blog/templates"
    private val other = "cake5/plugins/Other/templates"
    private val override = "cake5/templates/plugin/Blog"
    private val element = "element"
    private val cell = "cell"
    private val appSource = "cake5/src5"
    private val blogSource = "cake5/plugins/Blog/src"
    private val otherSource = "cake5/plugins/Other/src"

    private val settings get() = Settings.getInstance(project)

    override fun setUpTestFiles() {
        configurePlugin(CakeThreePluginConfig(pluginName = "Blog", namespace = "\\Blog", pluginPath = "plugins/Blog"))
        configurePlugin(CakeThreePluginConfig(pluginName = "Other", namespace = "\\Other", pluginPath = "plugins/Other"))
    }

    private fun sourceController(source: String, namespace: String, members: String, name: String = "Articles") =
        controller(
            name,
            members = members,
            namespace = "$namespace\\Controller",
            directory = "$source/Controller",
        )

    private fun widgetCell(source: String, namespace: String, variable: String) {
        myFixture.addFileToProject("$source/View/Cell/WidgetCell.php", """
            <?php
            namespace $namespace\View\Cell;
            class WidgetCell extends \Cake\View\Cell {
                public function display() { ${'$'}this->set('$variable', 1); }
            }
        """.trimIndent())
    }

    private fun appAction(variable: String = "appVar") =
        sourceController(appSource, "App", "public function index() { \$this->set('$variable', 1); }")

    private fun blogAction(variable: String = "blogVar") =
        sourceController(blogSource, "Blog", "public function index() { \$this->set('$variable', 1); }")

    private fun viewFile(file: PsiFile) = viewFileOf(project, settings, file.virtualFile)!!

    private fun variables(file: PsiFile): Set<String> =
        ViewVariableIndexService.lookupVariablesFromViewPathInSmartReadAction(project, settings, viewFile(file)).keys

    private fun exists(file: PsiFile, name: String) =
        ViewVariableIndexService.variableExistsInViewPath(project, settings, viewFile(file), name)

    private fun relatedOwners(file: PsiFile): Set<String> =
        ViewToControllerGotoRelatedProvider().getItems(file.firstChild).mapNotNull { item ->
            val method = item.element as? Method ?: PsiTreeUtil.getParentOfType(item.element, Method::class.java)
            method?.containingClass?.fqn
        }.toSet()

    private fun referringPaths(file: PsiFile): Set<String> =
        directReferencesTo(project, settings, viewFile(file)).map { it.path.substringAfter("/cake5/") }.toSet()

    private fun elementUsages(file: PsiFile): Set<String> =
        ElementToUsagesGotoRelatedProvider().getItems(file.firstChild)
            .mapNotNull { it.element?.containingFile?.virtualFile?.path?.substringAfter("/cake5/") }.toSet()

    fun `test plugin with own template keeps controller variables apart`() {
        appAction()
        blogAction()
        val appTemplate = template("Articles/index")
        val blogTemplate = template("Articles/index", directory = blog)

        assertEquals(setOf("appVar"), variables(appTemplate))
        assertEquals(setOf("blogVar"), variables(blogTemplate))
        assertFalse(exists(appTemplate, "blogVar"))
        assertTrue(exists(blogTemplate, "blogVar"))
    }

    fun `test plugin without its own template renders the app's`() {
        appAction()
        blogAction()
        val appTemplate = template("Articles/index")

        assertEquals(setOf("appVar", "blogVar"), variables(appTemplate))
        assertEquals(setOf("\\App\\Controller\\ArticlesController", "\\Blog\\Controller\\ArticlesController"), relatedOwners(appTemplate))
    }

    fun `test adding the plugin template drops the plugin's class from the app's`() {
        appAction()
        blogAction()
        val appTemplate = template("Articles/index")
        assertEquals(setOf("appVar", "blogVar"), variables(appTemplate))

        template("Articles/index", directory = blog)
        assertEquals(setOf("appVar"), variables(appTemplate))
        assertEquals(setOf("\\App\\Controller\\ArticlesController"), relatedOwners(appTemplate))
    }

    fun `test related items list only the matching class`() {
        appAction()
        blogAction()
        val appTemplate = template("Articles/index")
        val blogTemplate = template("Articles/index", directory = blog)

        assertEquals(setOf("\\App\\Controller\\ArticlesController"), relatedOwners(appTemplate))
        assertEquals(setOf("\\Blog\\Controller\\ArticlesController"), relatedOwners(blogTemplate))
        assertEquals(setOf("plugins/Blog/src/Controller/ArticlesController.php"), referringPaths(blogTemplate))
    }

    fun `test cell variables are kept apart`() {
        widgetCell(appSource, "App", "appVar")
        widgetCell(blogSource, "Blog", "blogVar")
        val appTemplate = template("$cell/Widget/display")
        val blogTemplate = template("$cell/Widget/display", directory = blog)

        assertEquals(setOf("appVar"), variables(appTemplate))
        assertEquals(setOf("blogVar"), variables(blogTemplate))
    }

    fun `test plugin cell without its own template renders the app's`() {
        widgetCell(appSource, "App", "appVar")
        widgetCell(blogSource, "Blog", "blogVar")
        assertEquals(setOf("appVar", "blogVar"), variables(template("$cell/Widget/display")))
    }

    fun `test prefixed render links to the plugin template, or the app's without one`() {
        sourceController(appSource, "App", "public function show() { \$this->render('Blog.other'); }", "Pages")
        val appTemplate = template("Pages/other")
        assertEquals(setOf("src5/Controller/PagesController.php"), referringPaths(appTemplate))

        val blogTemplate = template("Pages/other", directory = blog)
        assertEquals(emptySet<String>(), referringPaths(appTemplate))
        assertEquals(setOf("src5/Controller/PagesController.php"), referringPaths(blogTemplate))
    }

    fun `test render with an unconfigured prefix links to the app template named in full`() {
        sourceController(appSource, "App", "public function show() { \$this->render('Unknown.viewAll'); }", "Pages")
        val appTemplate = template("Pages/unknown.view_all")
        val pluginTemplate = template("Pages/view_all", directory = "cake5/plugins/Unknown/templates")

        assertEquals(setOf("src5/Controller/PagesController.php"), referringPaths(appTemplate))
        assertEquals(emptySet<String>(), referringPaths(pluginTemplate))
    }

    fun `test render with a prefix in another case than the configured plugin's does not reach the plugin`() {
        sourceController(appSource, "App", "public function show() { \$this->render('blog.other'); }", "Pages")
        val blogTemplate = template("Pages/other", directory = blog)
        val appTemplate = template("Pages/blog.other")

        assertEquals(emptySet<String>(), referringPaths(blogTemplate))
        assertEquals(setOf("src5/Controller/PagesController.php"), referringPaths(appTemplate))
    }

    fun `test element with an unconfigured prefix is used by the app element named in full`() {
        template("Pages/home", "\$this->element('Unknown.box', ['passed' => 1]);")
        val appElement = template("$element/Unknown.box")
        val pluginElement = template("$element/box", directory = "cake5/plugins/Unknown/templates")

        assertEquals(setOf("templates/Pages/home.php"), elementUsages(appElement))
        assertEquals(emptySet<String>(), elementUsages(pluginElement))
        assertEquals(setOf("passed"), variables(appElement))
    }

    fun `test a wrong-case prefix that inflects to a plugin's name is under the template path in the index`() {
        configurePlugin(CakeThreePluginConfig(pluginName = "lower", namespace = "\\Lower", pluginPath = "plugins/lower"))
        sourceController(appSource, "App", """
            public function show() {
                ${'$'}this->viewBuilder()->setTemplatePath('Nested');
                ${'$'}this->viewBuilder()->setTemplate('Lower.custom');
            }
            public function other() {
                ${'$'}this->viewBuilder()->setTemplatePath('Nested');
                ${'$'}this->render('Lower.viewAll');
            }
        """.trimIndent(), "Pages")

        assertEquals(setOf("src5/Controller/PagesController.php"), referringPaths(template("Nested/lower.custom")))
        assertEquals(setOf("src5/Controller/PagesController.php"), referringPaths(template("Nested/lower.view_all")))
    }

    fun `test render of another plugin never reaches the calling plugin`() {
        sourceController(blogSource, "Blog", "public function show() { \$this->render('Other.x'); }", "Pages")
        val blogTemplate = template("Pages/x", directory = blog)
        val appTemplate = template("Pages/x")
        val otherTemplate = template("Pages/x", directory = other)

        assertEquals(emptySet<String>(), referringPaths(blogTemplate))
        assertEquals(emptySet<String>(), referringPaths(appTemplate))
        assertEquals(setOf("plugins/Blog/src/Controller/PagesController.php"), referringPaths(otherTemplate))
    }

    fun `test cell call resolves in its prefix or the app, not the calling file`() {
        val caller = "\$this->cell('Blog.Widget');"
        val appCaller = template("Pages/home", caller)
        val appWidget = template("$cell/Widget/display")
        assertTrue(directReferencesTo(project, settings, viewFile(appWidget)).any { it.file == appCaller.virtualFile })

        val blogWidget = template("$cell/Widget/display", directory = blog)
        assertFalse(directReferencesTo(project, settings, viewFile(appWidget)).any { it.file == appCaller.virtualFile })
        assertTrue(directReferencesTo(project, settings, viewFile(blogWidget)).any { it.file == appCaller.virtualFile })

        val pluginCaller = template("Pages/home", "\$this->cell('Widget');", directory = blog)
        assertFalse(directReferencesTo(project, settings, viewFile(blogWidget)).any { it.file == pluginCaller.virtualFile })
        assertTrue(directReferencesTo(project, settings, viewFile(appWidget)).any { it.file == pluginCaller.virtualFile })
    }

    fun `test override template resolves to the plugin's controller`() {
        appAction()
        blogAction()
        val overrideTemplate = template("Articles/index", directory = override)

        assertEquals(setOf("blogVar"), variables(overrideTemplate))
        assertEquals(setOf("\\Blog\\Controller\\ArticlesController"), relatedOwners(overrideTemplate))
    }

    fun `test element data stays with the plugin of the calling template`() {
        val appElement = template("$element/shared")
        val blogElement = template("$element/shared", directory = blog)
        template("Pages/home", "\$this->element('shared', ['blogData' => 1]);", directory = blog)
        template("Pages/home", "\$this->element('shared', ['appData' => 1]);")

        assertEquals(setOf("appData"), variables(appElement))
        assertEquals(setOf("blogData"), variables(blogElement))
    }

    fun `test two calls in one template are told apart by offset`() {
        appAction()
        template("Articles/index", """
            ${'$'}this->element('Blog.shared', ['blogOnly' => 1]);
            ${'$'}this->element('shared', ['appOnly' => 1]);
        """.trimIndent())
        val appElement = template("$element/shared")
        val blogElement = template("$element/shared", directory = blog)

        assertEquals(setOf("appVar", "appOnly"), variables(appElement))
        assertEquals(setOf("blogOnly"), variables(blogElement) - "appVar")
    }

    fun `test element data past the lookup budget is still read`() {
        val shared = template("$element/shared")
        for (i in 1..20) {
            template("Pages/page$i", "\$this->element('shared', ['data$i' => 1]);")
        }
        assertEquals((1..20).map { "data$it" }.toSet(), variables(shared))
    }

    fun `test type follows the template's own class`() {
        sourceController(appSource, "App", "public function index() { \$this->set('shared', 1); }")
        sourceController(blogSource, "Blog", "public function index() { \$this->set('shared', 'text'); }")
        val appTemplate = template("Articles/index", "echo \$shared;")
        val blogTemplate = template("Articles/index", "echo \$shared;", directory = blog)

        assertEquals("int", variableType(appTemplate))
        assertEquals("string", variableType(blogTemplate))
    }

    private fun variableType(file: PsiFile): String =
        PsiTreeUtil.findChildrenOfType(file, Variable::class.java).first { it.name == "shared" }
            .type.global(project).types.map { it.removePrefix("\\") }.filterNot { it == "?" }.joinToString("|")

    fun `test element usages follow the rule from both elements`() {
        val appElement = template("$element/shared")
        val blogElement = template("$element/shared", directory = blog)
        template("Pages/plain", "\$this->element('shared');")
        template("Pages/prefixed", "\$this->element('Blog.shared');")
        template("Pages/plain", "\$this->element('shared');", directory = blog)

        assertEquals(setOf("templates/Pages/plain.php"), elementUsages(appElement))
        assertEquals(setOf("templates/Pages/prefixed.php", "plugins/Blog/templates/Pages/plain.php"), elementUsages(blogElement))
    }

    fun `test element in the override directory finds its usages`() {
        val overrideElement = template("$element/shared", directory = override)
        template("$element/unrelated", directory = blog)
        template("Pages/plain", "\$this->element('shared');", directory = blog)
        assertEquals(setOf("plugins/Blog/templates/Pages/plain.php"), elementUsages(overrideElement))
    }

    fun `test element in a fallback template follows the rendering plugin controller`() {
        blogAction()
        template("Articles/index", "\$this->element('shared');")
        val appElement = template("$element/shared")
        val blogElement = template("$element/shared", directory = blog)

        assertEquals(setOf("blogVar"), variables(blogElement))
        assertEquals(emptySet<String>(), variables(appElement))
    }

    fun `test prefixed hop keeps carried references`() {
        appAction()
        template("Articles/index", "\$this->element('Blog.a');")
        template("$element/a", "\$this->element('b');", directory = blog)
        val appB = template("$element/b")
        val blogB = template("$element/b", directory = blog)

        assertEquals(setOf("appVar"), variables(appB))
        assertEquals(emptySet<String>(), variables(blogB))
    }

    fun `test set in an including template follows the rendering class`() {
        blogAction()
        template("Articles/index", "\$this->set('fromTemplate', 1); \$this->element('shared', ['passed' => 1]);")
        val appElement = template("$element/shared")
        val blogElement = template("$element/shared", directory = blog)

        assertEquals(setOf("blogVar", "fromTemplate", "passed"), variables(blogElement))
        assertEquals(emptySet<String>(), variables(appElement))
    }

    fun `test configured vendor plugin is a plugin`() {
        updateSettings {
            pluginConfigs = listOf(com.daveme.chocolateCakePHP.CakeThreePluginConfig(
                pluginName = "Vendored", namespace = "\\Vendored", pluginPath = "vendor/acme/vendored"
            ))
        }
        val file = template("Articles/index", directory = "cake5/vendor/acme/vendored/templates")
        assertEquals("Vendored", viewFile(file).plugin)
        assertEquals("Articles/index", viewFile(file).templateKey)
    }
}
