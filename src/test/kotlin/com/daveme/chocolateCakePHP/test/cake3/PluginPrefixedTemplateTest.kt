package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.CakeThreePluginConfig
import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.ThemeConfig
import com.daveme.chocolateCakePHP.cake.parseCellName
import com.daveme.chocolateCakePHP.cake.CakeIcons
import com.daveme.chocolateCakePHP.controller.ControllerMethodLineMarker
import com.daveme.chocolateCakePHP.controller.ControllerTemplateName
import com.daveme.chocolateCakePHP.controller.NavigateToViewPopupHandler
import com.daveme.chocolateCakePHP.controller.controllerTemplateNames
import com.daveme.chocolateCakePHP.view.MissingViewFile
import com.daveme.chocolateCakePHP.view.MissingViewFileInspection
import com.daveme.chocolateCakePHP.view.cellCallResolution
import com.daveme.chocolateCakePHP.view.directReferencesTo
import com.daveme.chocolateCakePHP.view.viewCallResolution
import com.daveme.chocolateCakePHP.view.viewFileOf
import com.daveme.chocolateCakePHP.view.TemplateGotoDeclarationHandler
import com.daveme.chocolateCakePHP.view.ToggleBetweenControllerAndViewAction
import com.intellij.codeInsight.daemon.LineMarkerInfo
import com.intellij.icons.AllIcons
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.testFramework.TestActionEvent
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.AssignmentExpression
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.Variable

/**
 * A template name with a plugin prefix, given in a controller or cell, is looked up where CakePHP
 * renders it from.
 */
class PluginPrefixedTemplateTest : Cake3BaseTestCase() {

    private val blog = "cake3/plugins/Blog/src/Template"
    private val dark = "cake3/plugins/Dark/src/Template"

    private val settings get() = Settings.getInstance(project)

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake3/src/Controller/AppController.php")
        writeFile("$templatesDirectory/.keep", "")
        writeFile("$blog/.keep", "")
        configurePlugin(CakeThreePluginConfig(pluginName = "Blog", namespace = "\\Blog", pluginPath = "plugins/Blog"))
        myFixture.enableInspections(MissingViewFileInspection())
    }

    private fun lookedUp(file: PsiFile, name: String): ControllerTemplateName {
        val calls: List<PsiElement> =
            PsiTreeUtil.findChildrenOfType(file, MethodReference::class.java).filter { it.name == "render" || it.name == "setTemplate" } +
                PsiTreeUtil.findChildrenOfType(file, AssignmentExpression::class.java)
        return calls.flatMap { controllerTemplateNames(project, settings, it) }.first { it.literal.name == name }
    }

    private fun creates(file: PsiFile, name: String = "Blog.other"): List<String> =
        lookedUp(file, name).createPaths.map { it.fullPath.substringAfter("cake3/") }

    private fun targets(file: PsiFile, name: String = "Blog.other"): List<String> =
        lookedUp(file, name).files.map { it.virtualFile.path.substringAfter("/cake3/") }

    private fun warned(file: PsiFile): List<String> {
        configure(file)
        return myFixture.doHighlighting(HighlightSeverity.WEAK_WARNING)
            .filter { it.description?.startsWith("View file") == true }
            .map { it.text }
    }

    private fun referringPaths(file: PsiFile): Set<String> =
        directReferencesTo(project, settings, viewFileOf(project, settings, file.virtualFile)!!)
            .map { it.path.substringAfter("/cake3/") }.toSet()

    private fun methodMarker(file: PsiFile, action: String = "index"): LineMarkerInfo<*> {
        val method = PsiTreeUtil.findChildrenOfType(file, Method::class.java).first { it.name == action }
        return calculateLineMarkers(method.nameIdentifier!!, ControllerMethodLineMarker::class).single()
    }

    // The marker on the call that starts with the last \$this in the file:
    private fun callMarker(file: PsiFile): LineMarkerInfo<*> {
        val variable = PsiTreeUtil.findChildrenOfType(file, Variable::class.java).last { it.name == "this" }
        return calculateLineMarkers(variable.firstChild, ControllerMethodLineMarker::class).single()
    }

    private fun markerTargets(marker: LineMarkerInfo<*>): Set<String> =
        gotoRelatedItems(marker).mapNotNull { (it.element as? PsiFile)?.virtualFile?.path?.substringAfter("/cake3/") }.toSet()

    private fun markerCreates(marker: LineMarkerInfo<*>): List<String> {
        val paths = (marker.navigationHandler as NavigateToViewPopupHandler).allViewPaths
        return (paths.defaultViewPaths + paths.otherViewPaths).map { it.fullPath.substringAfter("cake3/") }
    }

    private fun markerDataViews(marker: LineMarkerInfo<*>): List<String> =
        (marker.navigationHandler as NavigateToViewPopupHandler).allViewPaths.dataViewPaths.map { it.fullPath.substringAfter("cake3/") }

    private fun assertFound(marker: LineMarkerInfo<*>, vararg paths: String) {
        assertEquals(CakeIcons.LOGO_PNG.toString(), marker.icon.toString())
        assertEquals(paths.toSet(), markerTargets(marker))
    }

    // The path under a templates directory

    fun `test a name without a slash is under the controller's directory in the plugin then the app`() {
        assertEquals(
            listOf("plugins/Blog/src/Template/Pages/view_all.ctp", "src/Template/Pages/view_all.ctp"),
            creates(controller("Pages", body = "\$this->render('Blog.viewAll');"), "Blog.viewAll")
        )
    }

    fun `test a name without a slash is under a template path, then the controller's directory`() {
        val file = controller("Pages", body = "\$this->viewBuilder()->setTemplatePath('Gadgets');\n\$this->viewBuilder()->setTemplate('Blog.viewAll');")
        assertEquals(
            listOf(
                "plugins/Blog/src/Template/Gadgets/view_all.ctp", "src/Template/Gadgets/view_all.ctp",
                "plugins/Blog/src/Template/Pages/view_all.ctp", "src/Template/Pages/view_all.ctp",
            ),
            creates(file, "Blog.viewAll")
        )
    }

    fun `test a name without a slash is under the routing prefix`() {
        assertEquals(
            listOf("plugins/Blog/src/Template/Admin/Pages/view_all.ctp", "src/Template/Admin/Pages/view_all.ctp"),
            creates(controller("Pages", namespace = "App\\Controller\\Admin", directory = "$controllerDirectory/Admin", body = "\$this->render('Blog.viewAll');"), "Blog.viewAll")
        )
    }

    fun `test a name with a slash is under the templates root`() {
        assertEquals(
            listOf("plugins/Blog/src/Template/Sub/viewAll.ctp", "src/Template/Sub/viewAll.ctp"),
            creates(controller("Pages", body = "\$this->render('Blog.Sub/viewAll');"), "Blog.Sub/viewAll")
        )
    }

    fun `test a name with a slash given to setTemplate is under the templates root`() {
        assertEquals(
            listOf("plugins/Blog/src/Template/Sub/viewAll.ctp", "src/Template/Sub/viewAll.ctp"),
            creates(controller("Pages", body = "\$this->viewBuilder()->setTemplate('Blog.Sub/viewAll');"), "Blog.Sub/viewAll")
        )
    }

    fun `test a name with a slash is under a template path, then the templates root`() {
        val file = controller("Pages", body = "\$this->viewBuilder()->setTemplatePath('Gadgets');\n\$this->render('Blog.Sub/viewAll');")
        assertEquals(
            listOf(
                "plugins/Blog/src/Template/Gadgets/Sub/viewAll.ctp", "src/Template/Gadgets/Sub/viewAll.ctp",
                "plugins/Blog/src/Template/Sub/viewAll.ctp", "src/Template/Sub/viewAll.ctp",
            ),
            creates(file, "Blog.Sub/viewAll")
        )
    }

    fun `test a name with a slash under a template path of the controller's name is under the templates root`() {
        val file = controller("Pages", body = "\$this->viewBuilder()->setTemplatePath('Pages');\n\$this->render('Blog.Sub/viewAll');")
        assertEquals(
            listOf("plugins/Blog/src/Template/Sub/viewAll.ctp", "src/Template/Sub/viewAll.ctp"),
            creates(file, "Blog.Sub/viewAll")
        )
    }

    fun `test a template path with a trailing slash is not the controller's name`() {
        val file = controller("Pages", body = "\$this->viewBuilder()->setTemplatePath('Pages/');\n\$this->render('Blog.Sub/viewAll');")
        assertEquals(
            listOf(
                "plugins/Blog/src/Template/Pages/Sub/viewAll.ctp", "src/Template/Pages/Sub/viewAll.ctp",
                "plugins/Blog/src/Template/Sub/viewAll.ctp", "src/Template/Sub/viewAll.ctp",
            ),
            creates(file, "Blog.Sub/viewAll")
        )
    }

    fun `test a name with a slash under a routing prefix is under the prefixed directory`() {
        assertEquals(
            listOf("plugins/Blog/src/Template/Admin/Pages/Sub/viewAll.ctp", "src/Template/Admin/Pages/Sub/viewAll.ctp"),
            creates(controller("Pages", namespace = "App\\Controller\\Admin", directory = "$controllerDirectory/Admin", body = "\$this->render('Blog.Sub/viewAll');"), "Blog.Sub/viewAll")
        )
    }

    fun `test a name with a slash in a cell is under the cell's directory`() {
        val file = cell("Lamp", "public function display() { \$this->viewBuilder()->setTemplate('Blog.Sub/viewAll'); }")
        assertEquals(
            listOf("plugins/Blog/src/Template/Cell/Lamp/Sub/viewAll.ctp", "src/Template/Cell/Lamp/Sub/viewAll.ctp"),
            creates(file, "Blog.Sub/viewAll")
        )
    }

    fun `test a slash after the prefix is under the templates root whatever the template path`() {
        val file = controller("Pages", body = "\$this->viewBuilder()->setTemplatePath('Gadgets');\n\$this->render('Blog./Sub/viewAll');")
        assertEquals(
            listOf("plugins/Blog/src/Template/Sub/viewAll.ctp", "src/Template/Sub/viewAll.ctp"),
            creates(file, "Blog./Sub/viewAll")
        )
    }

    fun `test setTemplate defaults to the last template path and render is under the one before it`() {
        val file = controller("Pages", body = """
            ${'$'}this->viewBuilder()->setTemplatePath('First');
            ${'$'}this->render('Blog.early');
            ${'$'}this->viewBuilder()->setTemplatePath('Second');
            ${'$'}this->viewBuilder()->setTemplate('Blog.late');
        """.trimIndent())
        assertEquals("plugins/Blog/src/Template/First/early.ctp", creates(file, "Blog.early").first())
        assertEquals("plugins/Blog/src/Template/Second/late.ctp", creates(file, "Blog.late").first())
    }

    // The marker

    fun `test the marker finds the plugin's template`() {
        template("Pages/other", directory = blog)
        val file = controller("Pages", body = "\$this->render('Blog.other');")
        assertFound(callMarker(file), "plugins/Blog/src/Template/Pages/other.ctp")
        assertTrue("plugins/Blog/src/Template/Pages/other.ctp" in markerTargets(methodMarker(file)))
    }

    fun `test the marker finds the app's template when the plugin lacks it`() {
        template("Pages/other")
        val file = controller("Pages", body = "\$this->render('Blog.other');")
        assertFound(callMarker(file), "src/Template/Pages/other.ctp")
        assertTrue("src/Template/Pages/other.ctp" in markerTargets(methodMarker(file)))
    }

    fun `test the marker finds the template in the app's override directory`() {
        template("Plugin/Blog/Pages/other")
        val file = controller("Pages", body = "\$this->viewBuilder()->setTemplate('Blog.other');")
        assertFound(callMarker(file), "src/Template/Plugin/Blog/Pages/other.ctp")
        assertTrue("src/Template/Plugin/Blog/Pages/other.ctp" in markerTargets(methodMarker(file)))
    }

    fun `test the marker finds a theme's template`() {
        updateSettings { themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/Dark")) }
        template("Pages/other", directory = dark)
        val file = controller("Pages", body = "\$this->render('Blog.other');")
        assertFound(callMarker(file), "plugins/Dark/src/Template/Pages/other.ctp")
        assertTrue("plugins/Dark/src/Template/Pages/other.ctp" in markerTargets(methodMarker(file)))
    }

    fun `test the marker of a missing prefixed name offers the plugin and the app`() {
        val file = controller("Pages", body = "\$this->render('Blog.other');")
        val call = callMarker(file)
        assertEquals(AllIcons.Actions.AddFile.toString(), call.icon.toString())
        assertEquals(listOf("plugins/Blog/src/Template/Pages/other.ctp", "src/Template/Pages/other.ctp"), markerCreates(call))
        assertContainsElements(markerCreates(methodMarker(file)), "plugins/Blog/src/Template/Pages/other.ctp", "src/Template/Pages/other.ctp")
    }

    fun `test the marker of an action with a prefixed and an unprefixed name has the files of both`() {
        template("Pages/other", directory = blog)
        template("Pages/plain")
        val file = controller("Pages", body = "\$this->render(\$wide ? 'Blog.other' : 'plain');")
        assertEquals(setOf("plugins/Blog/src/Template/Pages/other.ctp", "src/Template/Pages/plain.ctp"), markerTargets(methodMarker(file)))
    }

    fun `test the marker of a template path with a trailing slash goes under it`() {
        template("Pages/Sub/viewAll", directory = blog)
        val file = controller("Pages", body = "\$this->viewBuilder()->setTemplatePath('Pages/');\n\$this->render('Blog.Sub/viewAll');")
        assertFound(callMarker(file), "plugins/Blog/src/Template/Pages/Sub/viewAll.ctp")
    }

    fun `test the marker of a name with a slash under a routing prefix goes under the prefixed directory`() {
        template("Admin/Pages/Sub/viewAll", directory = blog)
        template("Sub/viewAll", directory = blog)
        assertFound(callMarker(controller("Pages", namespace = "App\\Controller\\Admin", directory = "$controllerDirectory/Admin", body = "\$this->render('Blog.Sub/viewAll');")), "plugins/Blog/src/Template/Admin/Pages/Sub/viewAll.ctp")
    }

    fun `test the marker of a name with a slash in a cell goes under the cell's directory`() {
        template("Cell/Lamp/Sub/viewAll", directory = blog)
        template("Sub/viewAll", directory = blog)
        val file = cell("Lamp", "public function display() { \$this->viewBuilder()->setTemplate('Blog.Sub/viewAll'); }")
        assertFound(callMarker(file), "plugins/Blog/src/Template/Cell/Lamp/Sub/viewAll.ctp")
    }

    // Data views

    fun `test the popup of a prefixed name offers its data views after the controller's directory`() {
        assertEquals(
            listOf(
                "plugins/Blog/src/Template/Pages/json/other.ctp", "src/Template/Pages/json/other.ctp",
                "plugins/Blog/src/Template/Pages/xml/other.ctp", "src/Template/Pages/xml/other.ctp",
            ),
            markerDataViews(callMarker(controller("Pages", body = "\$this->render('Blog.other');")))
        )
    }

    fun `test the popup of a name with a slash at the templates root offers its data views first`() {
        assertEquals(
            listOf(
                "plugins/Blog/src/Template/json/Sub/viewAll.ctp", "src/Template/json/Sub/viewAll.ctp",
                "plugins/Blog/src/Template/xml/Sub/viewAll.ctp", "src/Template/xml/Sub/viewAll.ctp",
            ),
            markerDataViews(callMarker(controller("Pages", body = "\$this->render('Blog.Sub/viewAll');")))
        )
    }

    fun `test the popup of a name with a slash after the prefix offers no data views`() {
        assertEmpty(markerDataViews(callMarker(controller("Pages", body = "\$this->render('Blog./Sub/viewAll');"))))
    }

    fun `test the plugin's data view is a target of the marker`() {
        template("Pages/json/other", directory = blog)
        assertFound(callMarker(controller("Pages", body = "\$this->render('Blog.other');")), "plugins/Blog/src/Template/Pages/json/other.ctp")
    }

    // The toggle action

    fun `test the toggle action goes from an action to the plugin's template`() {
        template("Pages/other", directory = blog)
        configure(writeFile("$controllerDirectory/PagesController.php", """
            <?php
            namespace App\Controller;

            class PagesController extends AppController
            {
                public function index()
                {
                    ${'$'}this->render('Blog.o<caret>ther');
                }
            }
        """.trimIndent()))
        val action = ToggleBetweenControllerAndViewAction()
        val context = SimpleDataContext.builder()
            .add(CommonDataKeys.PROJECT, project)
            .add(CommonDataKeys.EDITOR, myFixture.editor)
            .add(CommonDataKeys.VIRTUAL_FILE, myFixture.file.virtualFile)
            .build()
        action.actionPerformed(TestActionEvent.createTestEvent(action, context))
        val opened = FileEditorManager.getInstance(project).openFiles.map { it.path.substringAfter("/cake3/") }
        assertContainsElements(opened, "plugins/Blog/src/Template/Pages/other.ctp")
    }

    // Goto declaration

    private fun declarations(file: PsiFile, literal: String): List<String> {
        configure(file)
        myFixture.editor.caretModel.moveToOffset(myFixture.file.text.indexOf("'$literal'") + 1)
        return gotoDeclarationHandlerTargets(TemplateGotoDeclarationHandler()).orEmpty()
            .mapNotNull { (it as? PsiFile)?.virtualFile?.path?.substringAfter("/cake3/") }
    }

    fun `test goto declaration goes to the plugin's template, its override and the app's`() {
        template("Pages/other", directory = blog)
        template("Plugin/Blog/Pages/other")
        template("Pages/other")
        assertEquals(
            listOf("src/Template/Plugin/Blog/Pages/other.ctp", "plugins/Blog/src/Template/Pages/other.ctp", "src/Template/Pages/other.ctp"),
            declarations(controller("Pages", body = "\$this->render('Blog.other');"), "Blog.other")
        )
    }

    fun `test goto declaration goes to a theme's template`() {
        updateSettings { themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/Dark")) }
        template("Pages/other", directory = dark)
        assertEquals(
            listOf("plugins/Dark/src/Template/Pages/other.ctp"),
            declarations(controller("Pages", body = "\$this->viewBuilder()->setTemplate('Blog.other');"), "Blog.other")
        )
    }

    fun `test goto declaration of a name with a slash goes to the plugin's root`() {
        template("Sub/viewAll", directory = blog)
        template("Pages/Sub/viewAll", directory = blog)
        assertEquals(
            listOf("plugins/Blog/src/Template/Sub/viewAll.ctp"),
            declarations(controller("Pages", body = "\$this->render('Blog.Sub/viewAll');"), "Blog.Sub/viewAll")
        )
    }

    fun `test goto declaration on the path of a chained setTemplatePath goes under that path only`() {
        template("Gadgets/other", directory = blog)
        template("Pages/other", directory = blog)
        val file = controller("Pages", body = "\$this->viewBuilder()->setTemplatePath('Gadgets')->setTemplate('Blog.other');")
        assertEquals(listOf("plugins/Blog/src/Template/Gadgets/other.ctp"), declarations(file, "Gadgets"))
    }

    // The inspection

    fun `test a missing prefixed name is reported with the plugin and the app in its fix`() {
        val file = controller("Pages", body = "\$this->render('Blog.other');")
        assertEquals(listOf("'Blog.other'"), warned(file))
        val literal = PsiTreeUtil.findChildrenOfType(file, com.jetbrains.php.lang.psi.elements.StringLiteralExpression::class.java)
            .first { it.contents == "Blog.other" }
        assertEquals(
            listOf("plugins/Blog/src/Template/Pages/other.ctp", "src/Template/Pages/other.ctp"),
            MissingViewFile.of(literal)!!.createActions().map { it.destinationPath.substringAfter("cake3/") }
        )
    }

    fun `test a prefixed name in the plugin is not reported`() {
        template("Pages/other", directory = blog)
        assertEmpty(warned(controller("Pages", body = "\$this->render('Blog.other');")))
    }

    fun `test a prefixed name in the app is not reported`() {
        template("Pages/other")
        assertEmpty(warned(controller("Pages", body = "\$this->render('Blog.other');")))
    }

    fun `test a prefixed name in the app's override directory is not reported`() {
        template("Plugin/Blog/Pages/other")
        assertEmpty(warned(controller("Pages", body = "\$this->viewBuilder()->setTemplate('Blog.other');")))
    }

    fun `test a prefixed name in a theme is not reported`() {
        updateSettings { themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/Dark")) }
        template("Pages/other", directory = dark)
        assertEmpty(warned(controller("Pages", body = "\$this->render('Blog.other');")))
    }

    fun `test a prefixed name in a theme's override directory is not reported`() {
        updateSettings { themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/Dark")) }
        template("Plugin/Blog/Pages/other", directory = dark)
        assertEmpty(warned(controller("Pages", body = "\$this->render('Blog.other');")))
    }

    fun `test a name with an unconfigured prefix is not reported`() {
        assertEmpty(warned(controller("Pages", body = "\$this->render('Nope.other');")))
    }

    fun `test a missing interpolated prefixed name is reported`() {
        val file = controller("Pages", body = "\$plugin = 'Blog';\n\$this->render(\"\$plugin.other\");")
        assertEquals(listOf("\"\$plugin.other\""), warned(file))
    }

    // The order of the places

    fun `test the plugin's template comes before the app's override and the app`() {
        template("Pages/other", directory = blog)
        template("Plugin/Blog/Pages/other")
        template("Pages/other")
        assertEquals(
            listOf("src/Template/Plugin/Blog/Pages/other.ctp", "plugins/Blog/src/Template/Pages/other.ctp", "src/Template/Pages/other.ctp"),
            targets(controller("Pages", body = "\$this->render('Blog.other');"))
        )
    }

    fun `test a theme's override directory for the plugin comes before the theme`() {
        updateSettings { themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/Dark")) }
        template("Pages/other", directory = dark)
        template("Plugin/Blog/Pages/other", directory = dark)
        assertEquals(
            listOf("plugins/Dark/src/Template/Plugin/Blog/Pages/other.ctp", "plugins/Dark/src/Template/Pages/other.ctp"),
            targets(controller("Pages", body = "\$this->render('Blog.other');"))
        )
    }

    // The fallback to the other plugins

    fun `test a prefixed name only a theme in the plugin settings has is found`() {
        configurePlugin(CakeThreePluginConfig(pluginName = "Dark", namespace = "\\Dark", pluginPath = "plugins/Dark"))
        template("Pages/other", directory = dark)
        val file = controller("Pages", body = "\$this->render('Blog.other');")
        assertEquals(listOf("plugins/Dark/src/Template/Pages/other.ctp"), targets(file))
        assertEmpty(warned(file))
    }

    fun `test a prefixed name only a theme in the plugin settings has in its override directory is found`() {
        configurePlugin(CakeThreePluginConfig(pluginName = "Dark", namespace = "\\Dark", pluginPath = "plugins/Dark"))
        template("Plugin/Blog/Pages/other", directory = dark)
        assertEquals(listOf("plugins/Dark/src/Template/Plugin/Blog/Pages/other.ctp"), targets(controller("Pages", body = "\$this->render('Blog.other');")))
    }

    fun `test a prefixed name the plugin has is not looked for in the other plugins`() {
        configurePlugin(CakeThreePluginConfig(pluginName = "Dark", namespace = "\\Dark", pluginPath = "plugins/Dark"))
        template("Pages/other", directory = dark)
        template("Pages/other", directory = blog)
        val file = controller("Pages", body = "\$this->render('Blog.other');")
        assertEquals(listOf("plugins/Blog/src/Template/Pages/other.ctp"), targets(file))
        assertFalse(creates(file).any { it.startsWith("plugins/Dark") })
    }

    fun `test another plugin's name in a plugin controller is not looked for in the controller's plugin`() {
        configurePlugin(CakeThreePluginConfig(pluginName = "Other", namespace = "\\Other", pluginPath = "plugins/Other"))
        template("Pages/x", directory = blog)
        val file = controller("Pages", namespace = "Blog\\Controller", directory = "cake3/plugins/Blog/src/Controller", body = "\$this->render('Other.x');")
        assertEmpty(targets(file, "Other.x"))
        assertEquals(listOf("'Other.x'"), warned(file))
    }

    fun `test another plugin's name in a plugin cell is not looked for in the cell's plugin`() {
        configurePlugin(CakeThreePluginConfig(pluginName = "Other", namespace = "\\Other", pluginPath = "plugins/Other"))
        template("Cell/Lamp/x", directory = blog)
        val file = sourceClass("View/Cell/LampCell", "public function display() { \$this->viewBuilder()->setTemplate('Other.x'); }",
            parent = "\\Cake\\View\\Cell", source = "cake3/plugins/Blog/src", namespace = "Blog")
        assertEmpty(targets(file, "Other.x"))
        assertEquals(listOf("'Other.x'"), warned(file))
    }

    fun `test a prefixed element in a plugin's view file reaches that plugin's override directory for the prefix`() {
        configurePlugin(CakeThreePluginConfig(pluginName = "Dark", namespace = "\\Dark", pluginPath = "plugins/Dark"))
        template("Plugin/Blog/Element/sidebar", directory = dark)
        assertEmpty(warned(template("Pages/index", "echo \$this->element('Blog.sidebar');", directory = dark)))
    }

    // Themes in a view file

    fun `test a prefixed element only a theme has is found`() {
        updateSettings { themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/Dark")) }
        template("Element/sidebar", directory = dark)
        assertEmpty(warned(template("Pages/index", "echo \$this->element('Blog.sidebar');")))
    }

    fun `test a prefixed element in a theme's override directory for the plugin is found`() {
        updateSettings { themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/Dark")) }
        template("Plugin/Blog/Element/sidebar", directory = dark)
        assertEmpty(warned(template("Pages/index", "echo \$this->element('Blog.sidebar');")))
    }

    fun `test a prefixed render in a view file only a theme has is found`() {
        updateSettings { themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/Dark")) }
        template("Pages/other", directory = dark)
        assertEmpty(warned(template("Pages/index", "echo \$this->render('Blog.other');")))
    }

    fun `test a plugin cell's template only a theme has is found`() {
        updateSettings { themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/Dark")) }
        template("Cell/Lamp/display", directory = dark)
        val caller = template("Pages/index", "echo \$this->cell('Blog.Lamp');")
        val files = cellCallResolution(project, settings, caller.virtualFile, parseCellName("Blog.Lamp")!!, "Cell/Lamp/display")!!
            .files(project).map { it.virtualFile.path.substringAfter("/cake3/") }
        assertEquals(listOf("plugins/Dark/src/Template/Cell/Lamp/display.ctp"), files)
    }

    fun `test the plugin's element comes before the theme's`() {
        updateSettings { themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/Dark")) }
        template("Element/sidebar", directory = dark)
        template("Element/sidebar", directory = blog)
        val caller = template("Pages/index", "echo \$this->element('Blog.sidebar');")
        val files = viewCallResolution(project, settings, caller.virtualFile, "element", "Blog.sidebar")!!
            .files(project).map { it.virtualFile.path.substringAfter("/cake3/") }
        assertEquals(listOf("plugins/Blog/src/Template/Element/sidebar.ctp", "plugins/Dark/src/Template/Element/sidebar.ctp"), files)
    }

    // The index

    fun `test the plugin's template is linked to a setTemplate of a prefixed name`() {
        controller("Pages", body = "\$this->viewBuilder()->setTemplate('Blog.other');")
        assertEquals(setOf("src/Controller/PagesController.php"), referringPaths(template("Pages/other", directory = blog)))
    }

    fun `test the plugin's template is linked to a setTemplate under a template path`() {
        controller("Pages", body = "\$this->viewBuilder()->setTemplatePath('Gadgets');\n\$this->viewBuilder()->setTemplate('Blog.other');")
        assertEquals(setOf("src/Controller/PagesController.php"), referringPaths(template("Gadgets/other", directory = blog)))
    }

    fun `test the plugin's template at the root is linked to a name with a slash`() {
        controller("Pages", body = "\$this->render('Blog.Sub/viewAll');")
        assertEquals(setOf("src/Controller/PagesController.php"), referringPaths(template("Sub/viewAll", directory = blog)))
        assertEmpty(referringPaths(template("Pages/Sub/viewAll", directory = blog)))
    }

    fun `test the plugin's template and the app's override of it are both linked`() {
        controller("Pages", body = "\$this->viewBuilder()->setTemplate('Blog.other');\n\$this->render('Blog.another');")
        val pluginOther = template("Pages/other", directory = blog)
        val overrideOther = template("Plugin/Blog/Pages/other")
        val pluginAnother = template("Pages/another", directory = blog)
        val overrideAnother = template("Plugin/Blog/Pages/another")
        for (file in listOf(pluginOther, overrideOther, pluginAnother, overrideAnother)) {
            assertEquals(setOf("src/Controller/PagesController.php"), referringPaths(file))
        }
    }

    fun `test a template path with a trailing slash links the template under it`() {
        controller("Pages", body = "\$this->viewBuilder()->setTemplatePath('Pages/');\n\$this->render('Blog.Sub/viewAll');")
        assertEquals(setOf("src/Controller/PagesController.php"), referringPaths(template("Pages/Sub/viewAll", directory = blog)))
    }

    fun `test a name with a slash under a routing prefix links the template under the prefixed directory`() {
        controller("Pages", namespace = "App\\Controller\\Admin", directory = "$controllerDirectory/Admin", body = "\$this->render('Blog.Sub/viewAll');")
        assertEquals(setOf("src/Controller/Admin/PagesController.php"), referringPaths(template("Admin/Pages/Sub/viewAll", directory = blog)))
        assertEmpty(referringPaths(template("Sub/viewAll", directory = blog)))
    }

    fun `test a name with a slash in a cell links the template under the cell's directory`() {
        cell("Lamp", "public function display() { \$this->viewBuilder()->setTemplate('Blog.Sub/viewAll'); }")
        assertEquals(setOf("src/View/Cell/LampCell.php"), referringPaths(template("Cell/Lamp/Sub/viewAll", directory = blog)))
    }
}
