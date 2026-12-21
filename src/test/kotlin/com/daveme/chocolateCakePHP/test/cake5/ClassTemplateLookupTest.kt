package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.CakeThreePluginConfig
import com.daveme.chocolateCakePHP.ThemeConfig
import com.daveme.chocolateCakePHP.cake.CakeIcons
import com.daveme.chocolateCakePHP.controller.ControllerMethodLineMarker
import com.daveme.chocolateCakePHP.controller.CreateViewFileAction
import com.daveme.chocolateCakePHP.createViewActionPopupFromAllViewPaths
import com.daveme.chocolateCakePHP.controller.NavigateToViewPopupHandler
import com.daveme.chocolateCakePHP.controller.controllerTemplateNames
import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.view.MissingViewFile
import com.daveme.chocolateCakePHP.view.MissingViewFileInspection
import com.daveme.chocolateCakePHP.view.TemplateGotoDeclarationHandler
import com.daveme.chocolateCakePHP.view.viewfileindex.ElementType
import com.daveme.chocolateCakePHP.view.viewfileindex.ViewFileDataIndexer
import com.intellij.codeInsight.daemon.LineMarkerInfo
import com.intellij.icons.AllIcons
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.indexing.FileContentImpl
import com.jetbrains.php.lang.psi.elements.AssignmentExpression
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

/**
 * The templates a controller names are looked for where CakePHP looks for them: in its plugin's
 * override directory in the app, its plugin, the app and the themes, and in the other plugins
 * only when none of these has the file.
 */
class ClassTemplateLookupTest : Cake5BaseTestCase() {

    private val blogTemplates = "cake5/plugins/Blog/templates"
    private val unrelatedTemplates = "cake5/vendor/test/test_plugin/templates"

    private val explicitTypes = setOf(ElementType.METHOD_REFERENCE, ElementType.VIEW_BUILDER, ElementType.FIELD_ASSIGNMENT)

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake5/src5/Controller/AppController.php")
        writeFile("$templatesDirectory/.keep", "")
        writeFile("$blogTemplates/.keep", "")
        configurePlugin(CakeThreePluginConfig(pluginName = "Blog", namespace = "\\Blog", pluginPath = "plugins/Blog"))
        myFixture.enableInspections(MissingViewFileInspection())
    }

    // A Blog controller, in a source directory named like the app's or not:
    private fun blogController(body: String, sourceDirectory: String = "src5") =
        controller("Articles", body = body, namespace = "Blog\\Controller",
            directory = "cake5/plugins/Blog/$sourceDirectory/Controller")

    private fun warned(file: PsiFile): List<String> {
        configure(file)
        return myFixture.doHighlighting(HighlightSeverity.WEAK_WARNING)
            .filter { it.description?.startsWith("View file") == true }
            .map { it.text }
    }

    private fun literal(file: PsiFile, contents: String): StringLiteralExpression =
        PsiTreeUtil.findChildrenOfType(file, StringLiteralExpression::class.java).first { it.contents == contents }

    private fun createPaths(file: PsiFile, name: String): List<String> {
        configure(file)
        return MissingViewFile.of(literal(file, name))!!.createActions().map { it.destinationPath.substringAfter("cake5/") }
    }

    private fun actionMarker(file: PsiFile, action: String = "index"): LineMarkerInfo<*> {
        val method = PsiTreeUtil.findChildrenOfType(file, Method::class.java).first { it.name == action }
        return calculateLineMarkers(method.nameIdentifier!!, ControllerMethodLineMarker::class).single()
    }

    private fun targets(marker: LineMarkerInfo<*>): Set<String> =
        gotoRelatedItems(marker)
            .mapNotNull { (it.element as? PsiFile)?.virtualFile?.path?.substringAfter("/src/cake5/") }
            .toSet()

    private fun popup(marker: LineMarkerInfo<*>) = (marker.navigationHandler as NavigateToViewPopupHandler).allViewPaths

    private fun creates(marker: LineMarkerInfo<*>): List<String> {
        val paths = popup(marker)
        return (paths.defaultViewPaths + paths.otherViewPaths).map { it.fullPath.substringAfter("cake5/") }
    }

    private fun dataViews(marker: LineMarkerInfo<*>): List<Pair<String, String>> =
        popup(marker).dataViewPaths.map { it.label to it.fullPath.substringAfter("cake5/") }

    private fun gotoTargetPaths(): List<String> =
        gotoTargets<TemplateGotoDeclarationHandler>()
            .mapNotNull { (it as? PsiFile)?.virtualFile?.path?.substringAfter("/cake5/") }

    // The three rows of the plan's table

    fun `test a plugin controller finds a template in the app's override directory`() {
        template("plugin/Blog/Articles/other")
        assertEmpty(warned(blogController("\$this->render('other');")))
    }

    fun `test a plugin controller finds a template in the app's override directory with another source directory`() {
        template("plugin/Blog/Articles/other")
        assertEmpty(warned(blogController("\$this->render('other');", sourceDirectory = "src")))
    }

    fun `test a plugin controller falls back to the app's template`() {
        template("Articles/other")
        assertEmpty(warned(blogController("\$this->render('other');")))
    }

    fun `test a plugin controller with another source directory falls back to the app's template`() {
        template("Articles/other")
        assertEmpty(warned(blogController("\$this->render('other');", sourceDirectory = "src")))
    }

    fun `test an app controller finds a template only a plugin has`() {
        template("Movie/other", directory = unrelatedTemplates)
        assertEmpty(warned(controller("Movie", body = "\$this->render('other');")))
    }

    fun `test the marker of a plugin controller targets the override directory and the app`() {
        template("plugin/Blog/Articles/index")
        template("Articles/index")
        val marker = actionMarker(blogController("echo 1;"))
        assertEquals(setOf("templates/plugin/Blog/Articles/index.php", "templates/Articles/index.php"), targets(marker))
    }

    fun `test goto declaration in a plugin controller goes to the app's template`() {
        template("Articles/other")
        configure(blogController("\$this->render('<caret>other');"))
        assertEquals(listOf("templates/Articles/other.php"), gotoTargetPaths())
    }

    fun `test goto declaration in a plugin controller with no templates directory goes to the app's template`() {
        configurePlugin(CakeThreePluginConfig(pluginName = "Shop", namespace = "\\Shop", pluginPath = "plugins/Shop"))
        template("Orders/other")
        val file = controller("Orders", body = "\$this->render('<caret>other');", namespace = "Shop\\Controller",
            directory = "cake5/plugins/Shop/src5/Controller")
        configure(file)
        assertEquals(listOf("templates/Orders/other.php"), gotoTargetPaths())
    }

    fun `test goto declaration in an app controller goes to a template only a plugin has`() {
        template("Movie/other", directory = unrelatedTemplates)
        configure(controller("Movie", body = "\$this->render('<caret>other');"))
        assertEquals(listOf("vendor/test/test_plugin/templates/Movie/other.php"), gotoTargetPaths())
    }

    // Creating

    fun `test a plugin controller's missing template offers the plugin then the app`() {
        assertEquals(
            listOf("plugins/Blog/templates/Articles/other.php", "templates/Articles/other.php"),
            createPaths(blogController("\$this->render('other');"), "other")
        )
    }

    fun `test the marker of a plugin controller's missing template offers the plugin then the app`() {
        val marker = actionMarker(blogController("echo 1;"))
        assertEquals(AllIcons.Actions.AddFile.toString(), marker.icon.toString())
        assertEquals(listOf("plugins/Blog/templates/Articles/index.php", "templates/Articles/index.php"), creates(marker))
    }

    fun `test a template only an unrelated plugin has is not offered there`() {
        template("Movie/index", directory = unrelatedTemplates)
        val marker = actionMarker(controller("Movie", body = "echo 1;"))
        assertEquals(setOf("vendor/test/test_plugin/templates/Movie/index.php"), targets(marker))
        assertEquals(listOf("templates/Movie/index.php"), creates(marker))
    }

    fun `test an unrelated plugin's template is not a target beside the app's`() {
        template("Movie/index", directory = unrelatedTemplates)
        template("Movie/index")
        val marker = actionMarker(controller("Movie", body = "echo 1;"))
        assertEquals(setOf("templates/Movie/index.php"), targets(marker))
    }

    // Themes

    fun `test a theme's template is found from a controller with the theme in the theme settings`() {
        updateSettings { themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/Dark")) }
        template("Movie/index", directory = "cake5/plugins/Dark/templates")
        val marker = actionMarker(controller("Movie", body = "echo 1;"))
        assertEquals(CakeIcons.LOGO_PNG.toString(), marker.icon.toString())
        assertEquals(setOf("plugins/Dark/templates/Movie/index.php"), targets(marker))
    }

    fun `test a theme's template is found from a controller with the theme only in the plugin settings`() {
        configurePlugin(CakeThreePluginConfig(pluginName = "Dark", namespace = "\\Dark", pluginPath = "plugins/Dark"))
        template("Movie/index", directory = "cake5/plugins/Dark/templates")
        val marker = actionMarker(controller("Movie", body = "echo 1;"))
        assertEquals(setOf("plugins/Dark/templates/Movie/index.php"), targets(marker))
    }

    fun `test an element only a theme in the plugin settings has is not reported`() {
        configurePlugin(CakeThreePluginConfig(pluginName = "Dark", namespace = "\\Dark", pluginPath = "plugins/Dark"))
        template("element/sidebar", directory = "cake5/plugins/Dark/templates")
        assertEmpty(warned(template("Movie/index", "echo \$this->element('sidebar');")))
    }

    // More than one kind of templates directory

    fun `test an app with both templates and src Template finds a template in either`() {
        writeFile("cake5/src5/Template/Movie/legacy.ctp", "<?php echo 1;\n")
        template("Movie/modern")
        val file = controller("Movie", body = "\$this->render('legacy');\n\$this->render('modern');")
        assertEmpty(warned(file))
    }

    // The index and the PSI

    fun `test the index and the PSI give the same names`() {
        val file = controller("Movie", body = """
            ${'$'}this->viewBuilder()->setTemplatePath('Shared');
            ${'$'}this->viewBuilder()->setTemplate('fooBar');
            ${'$'}this->render('Other/thing');
            ${'$'}this->render('/Absolute/path');
            ${'$'}this->view = 'viewName';
            ${'$'}this->render('Blog.otherThing');
            ${'$'}this->render('Blog.Sub/thing');
        """.trimIndent())
        val indexed = ViewFileDataIndexer.map(FileContentImpl.createByFile(file.virtualFile, project))
            // The calls' own names, without an action's implicit template or its template under a path:
            .filterValues { references ->
                references.any { it.elementType in explicitTypes && it.methodName != "setTemplatePath" }
            }
            .keys
        val settings = Settings.getInstance(project)
        val calls = PsiTreeUtil.findChildrenOfType(file, MethodReference::class.java).filter { it.name == "render" || it.name == "setTemplate" } +
            PsiTreeUtil.findChildrenOfType(file, AssignmentExpression::class.java)
        val psiKeys = calls.flatMap { call: PsiElement -> controllerTemplateNames(project, settings, call) }
            .flatMap { name -> name.createPaths.map { it.pathWithoutTemplate.substringBeforeLast('.') } }
            .toSet()
        assertEquals(
            setOf(
                "Shared/foo_bar", "Movie/foo_bar", "Shared/Other/thing", "Movie/Other/thing", "Absolute/path", "Movie/view_name",
                "Shared/other_thing", "Movie/other_thing", "Shared/Sub/thing", "Sub/thing",
            ),
            psiKeys
        )
        assertEquals(psiKeys, indexed)
    }

    // Data views

    fun `test the popup of an action offers a data view for each extension`() {
        val marker = actionMarker(controller("Widgets", body = "echo 1;"))
        assertEquals(
            listOf("JSON" to "templates/Widgets/json/index.php", "XML" to "templates/Widgets/xml/index.php"),
            dataViews(marker)
        )
    }

    fun `test the popup of a plugin action offers its data views in the plugin then the app`() {
        val marker = actionMarker(blogController("echo 1;"))
        assertEquals(
            listOf(
                "JSON" to "plugins/Blog/templates/Articles/json/index.php",
                "JSON" to "templates/Articles/json/index.php",
                "XML" to "plugins/Blog/templates/Articles/xml/index.php",
                "XML" to "templates/Articles/xml/index.php",
            ),
            dataViews(marker)
        )
    }

    // The title and path of each data view the popup offers to create:
    private fun dataViewActions(marker: LineMarkerInfo<*>): List<Pair<String, String>> =
        createViewActionPopupFromAllViewPaths(popup(marker)).childActionsOrStubs
            .filterIsInstance<CreateViewFileAction>()
            .filter { it.templatePresentation.text.contains(" View File") && !it.templatePresentation.text.contains("Custom") }
            .map { it.templatePresentation.text.substringBefore(" cake5/") to it.destinationPath.substringAfter("cake5/") }

    fun `test the popup of an action offers to create each data view`() {
        val marker = actionMarker(controller("Widgets", body = "echo 1;"))
        assertEquals(
            listOf(
                "Create JSON View File" to "templates/Widgets/json/index.php",
                "Create XML View File" to "templates/Widgets/xml/index.php",
            ),
            dataViewActions(marker)
        )
    }

    fun `test the popup of a plugin action offers to create each data view in the plugin and the app`() {
        val marker = actionMarker(blogController("echo 1;"))
        assertEquals(
            listOf(
                "Create JSON View File" to "plugins/Blog/templates/Articles/json/index.php",
                "Create JSON View File" to "templates/Articles/json/index.php",
                "Create XML View File" to "plugins/Blog/templates/Articles/xml/index.php",
                "Create XML View File" to "templates/Articles/xml/index.php",
            ),
            dataViewActions(marker)
        )
        val titles = createViewActionPopupFromAllViewPaths(popup(marker)).childActionsOrStubs
            .filterIsInstance<CreateViewFileAction>().map { it.templatePresentation.text }
        assertEquals(titles.size, titles.toSet().size)
    }

    fun `test the popup follows the data view extensions in the settings`() {
        updateSettings { dataViewExtensions = listOf("json", "csv") }
        val added = actionMarker(controller("Widgets", body = "echo 1;"))
        assertEquals(listOf("JSON", "CSV"), dataViews(added).map { it.first })
        updateSettings { dataViewExtensions = listOf("xml") }
        val removed = actionMarker(controller("Widgets", body = "echo 1;"))
        assertEquals(listOf("XML"), dataViews(removed).map { it.first })
    }

    fun `test an existing data view is a target of the marker`() {
        template("Widgets/json/index")
        val marker = actionMarker(controller("Widgets", body = "echo 1;"))
        assertEquals(setOf("templates/Widgets/json/index.php"), targets(marker))
    }
}
