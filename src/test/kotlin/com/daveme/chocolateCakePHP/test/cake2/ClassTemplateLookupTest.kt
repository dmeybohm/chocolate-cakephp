package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.CakeIcons
import com.daveme.chocolateCakePHP.controller.ControllerMethodLineMarker
import com.daveme.chocolateCakePHP.controller.CreateViewFileAction
import com.daveme.chocolateCakePHP.controller.NavigateToViewPopupHandler
import com.daveme.chocolateCakePHP.controller.controllerTemplateNames
import com.daveme.chocolateCakePHP.createViewActionPopupFromAllViewPaths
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
 * override directory in the app, its plugin, the app and the themes. A theme is not a plugin in
 * CakePHP 2, so the other plugins are never looked in.
 */
class ClassTemplateLookupTest : Cake2BaseTestCase() {

    private val blogTemplates = "cake2/app/Plugin/Blog/View"
    private val unrelatedTemplates = "cake2/app/Plugin/Other/View"

    private val explicitTypes = setOf(ElementType.METHOD_REFERENCE, ElementType.VIEW_BUILDER, ElementType.FIELD_ASSIGNMENT)

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake2/app/Controller/AppController.php")
        writeFile("$templatesDirectory/.keep", "")
        writeFile("$blogTemplates/.keep", "")
        configurePlugin(CakeTwoPluginConfig(pluginName = "Blog", pluginPath = "app/Plugin/Blog"))
        myFixture.enableInspections(MissingViewFileInspection())
    }

    private fun blogController(body: String) =
        controller("Articles", body = body, namespace = null, directory = "cake2/app/Plugin/Blog/Controller")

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
        return MissingViewFile.of(literal(file, name))!!.createActions().map { it.destinationPath.substringAfter("cake2/") }
    }

    private fun actionMarker(file: PsiFile, action: String = "index"): LineMarkerInfo<*> {
        val method = PsiTreeUtil.findChildrenOfType(file, Method::class.java).first { it.name == action }
        return calculateLineMarkers(method.nameIdentifier!!, ControllerMethodLineMarker::class).single()
    }

    private fun targets(marker: LineMarkerInfo<*>): Set<String> =
        gotoRelatedItems(marker)
            .mapNotNull { (it.element as? PsiFile)?.virtualFile?.path?.substringAfter("/src/cake2/") }
            .toSet()

    private fun popup(marker: LineMarkerInfo<*>) = (marker.navigationHandler as NavigateToViewPopupHandler).allViewPaths

    private fun creates(marker: LineMarkerInfo<*>): List<String> {
        val paths = popup(marker)
        return (paths.defaultViewPaths + paths.otherViewPaths).map { it.fullPath.substringAfter("cake2/") }
    }

    private fun dataViews(marker: LineMarkerInfo<*>): List<Pair<String, String>> =
        popup(marker).dataViewPaths.map { it.label to it.fullPath.substringAfter("cake2/") }

    // The title and path of each data view the popup offers to create:
    private fun dataViewActions(marker: LineMarkerInfo<*>): List<Pair<String, String>> =
        createViewActionPopupFromAllViewPaths(popup(marker)).childActionsOrStubs
            .filterIsInstance<CreateViewFileAction>()
            .filter { it.templatePresentation.text.contains(" View File") && !it.templatePresentation.text.contains("Custom") }
            .map { it.templatePresentation.text.substringBefore(" cake2/") to it.destinationPath.substringAfter("cake2/") }

    private fun gotoTargetPaths(): List<String> =
        gotoTargets<TemplateGotoDeclarationHandler>()
            .mapNotNull { (it as? PsiFile)?.virtualFile?.path?.substringAfter("/cake2/") }

    // The keys the PSI side gives for the calls in [file], and those the index gives:
    private fun psiAndIndexedKeys(file: PsiFile): Pair<Set<String>, Set<String>> {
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
        return psiKeys to indexed
    }

    // The three rows of the plan's table

    fun `test a plugin controller finds a template in the app's override directory`() {
        template("Plugin/Blog/Articles/other")
        assertEmpty(warned(blogController("\$this->render('other');")))
    }

    fun `test a plugin controller falls back to the app's template`() {
        template("Articles/other")
        assertEmpty(warned(blogController("\$this->render('other');")))
    }

    fun `test an app controller does not find a template only a plugin has`() {
        template("Movie/other", directory = unrelatedTemplates)
        assertEquals(listOf("'other'"), warned(controller("Movie", body = "\$this->render('other');")))
    }

    fun `test the marker of a plugin controller targets the override directory and the app`() {
        template("Plugin/Blog/Articles/index")
        template("Articles/index")
        val marker = actionMarker(blogController("echo 1;"))
        assertEquals(setOf("app/View/Plugin/Blog/Articles/index.ctp", "app/View/Articles/index.ctp"), targets(marker))
    }

    fun `test goto declaration in a plugin controller goes to the app's template`() {
        template("Articles/other")
        configure(blogController("\$this->render('<caret>other');"))
        assertEquals(listOf("app/View/Articles/other.ctp"), gotoTargetPaths())
    }

    fun `test goto declaration in a plugin controller with no templates directory goes to the app's template`() {
        template("Orders/other")
        configure(controller("Orders", body = "\$this->render('<caret>other');", namespace = null,
            directory = "cake2/app/Plugin/Shop/Controller"))
        assertEquals(listOf("app/View/Orders/other.ctp"), gotoTargetPaths())
    }

    fun `test goto declaration in an app controller does not go to a template only a plugin has`() {
        template("Movie/other", directory = unrelatedTemplates)
        configure(controller("Movie", body = "\$this->render('<caret>other');"))
        assertEmpty(gotoTargetPaths())
    }

    // Creating

    fun `test a plugin controller's missing template offers the plugin then the app`() {
        assertEquals(
            listOf("app/Plugin/Blog/View/Articles/other.ctp", "app/View/Articles/other.ctp"),
            createPaths(blogController("\$this->render('other');"), "other")
        )
    }

    fun `test the marker of a plugin controller's missing template offers the plugin then the app`() {
        val marker = actionMarker(blogController("echo 1;"))
        assertEquals(AllIcons.Actions.AddFile.toString(), marker.icon.toString())
        assertEquals(listOf("app/Plugin/Blog/View/Articles/index.ctp", "app/View/Articles/index.ctp"), creates(marker))
    }

    fun `test a template only an unrelated plugin has is not a target and not offered there`() {
        template("Movie/index", directory = unrelatedTemplates)
        val marker = actionMarker(controller("Movie", body = "echo 1;"))
        assertEquals(AllIcons.Actions.AddFile.toString(), marker.icon.toString())
        assertEmpty(targets(marker))
        assertEquals(listOf("app/View/Movie/index.ctp"), creates(marker))
    }

    fun `test an unrelated plugin's template is not a target beside the app's`() {
        template("Movie/index", directory = unrelatedTemplates)
        template("Movie/index")
        val marker = actionMarker(controller("Movie", body = "echo 1;"))
        assertEquals(setOf("app/View/Movie/index.ctp"), targets(marker))
    }

    // Themes

    fun `test a theme's template is found from a controller`() {
        template("Themed/Dark/Movie/index")
        val marker = actionMarker(controller("Movie", body = "echo 1;"))
        assertEquals(CakeIcons.LOGO_PNG.toString(), marker.icon.toString())
        assertEquals(setOf("app/View/Themed/Dark/Movie/index.ctp"), targets(marker))
    }

    fun `test an element only a theme has is not reported`() {
        template("Themed/Dark/Elements/sidebar")
        assertEmpty(warned(template("Movie/index", "echo \$this->element('sidebar');")))
    }

    // The index and the PSI

    fun `test the index and the PSI give the same names`() {
        val file = controller("Movie", body = """
            ${'$'}this->render('Other/thing');
            ${'$'}this->render('/Absolute/path');
            ${'$'}this->view = 'viewName';
        """.trimIndent())
        val (psiKeys, indexed) = psiAndIndexedKeys(file)
        assertEquals(setOf("Movie/Other/thing", "Absolute/path", "Movie/view_name"), psiKeys)
        assertEquals(psiKeys, indexed)
    }

    // Data views

    fun `test the popup of an action offers a data view for each extension`() {
        val marker = actionMarker(controller("Widgets", body = "echo 1;"))
        assertEquals(
            listOf("JSON" to "app/View/Widgets/json/index.ctp", "XML" to "app/View/Widgets/xml/index.ctp"),
            dataViews(marker)
        )
    }

    fun `test the popup of an action offers to create each data view`() {
        val marker = actionMarker(controller("Widgets", body = "echo 1;"))
        assertEquals(
            listOf(
                "Create JSON View File" to "app/View/Widgets/json/index.ctp",
                "Create XML View File" to "app/View/Widgets/xml/index.ctp",
            ),
            dataViewActions(marker)
        )
    }

    fun `test the popup of a plugin action offers to create each data view in the plugin and the app`() {
        val marker = actionMarker(blogController("echo 1;"))
        assertEquals(
            listOf(
                "Create JSON View File" to "app/Plugin/Blog/View/Articles/json/index.ctp",
                "Create JSON View File" to "app/View/Articles/json/index.ctp",
                "Create XML View File" to "app/Plugin/Blog/View/Articles/xml/index.ctp",
                "Create XML View File" to "app/View/Articles/xml/index.ctp",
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
        assertEquals(setOf("app/View/Widgets/json/index.ctp"), targets(marker))
    }
}
