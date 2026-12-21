package com.daveme.chocolateCakePHP.test.cake5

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
class PluginPrefixedTemplateTest : Cake5BaseTestCase() {

    private val blog = "cake5/plugins/Blog/templates"
    private val dark = "cake5/plugins/Dark/templates"

    private val settings get() = Settings.getInstance(project)

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake5/src5/Controller/AppController.php")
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
        lookedUp(file, name).createPaths.map { it.fullPath.substringAfter("cake5/") }

    private fun targets(file: PsiFile, name: String = "Blog.other"): List<String> =
        lookedUp(file, name).files.map { it.virtualFile.path.substringAfter("/cake5/") }

    private fun warned(file: PsiFile): List<String> {
        configure(file)
        return myFixture.doHighlighting(HighlightSeverity.WEAK_WARNING)
            .filter { it.description?.startsWith("View file") == true }
            .map { it.text }
    }

    private fun referringPaths(file: PsiFile): Set<String> =
        directReferencesTo(project, settings, viewFileOf(project, settings, file.virtualFile)!!)
            .map { it.path.substringAfter("/cake5/") }.toSet()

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
        gotoRelatedItems(marker).mapNotNull { (it.element as? PsiFile)?.virtualFile?.path?.substringAfter("/cake5/") }.toSet()

    private fun markerCreates(marker: LineMarkerInfo<*>): List<String> {
        val paths = (marker.navigationHandler as NavigateToViewPopupHandler).allViewPaths
        return (paths.defaultViewPaths + paths.otherViewPaths).map { it.fullPath.substringAfter("cake5/") }
    }

    private fun markerDataViews(marker: LineMarkerInfo<*>): List<String> =
        (marker.navigationHandler as NavigateToViewPopupHandler).allViewPaths.dataViewPaths.map { it.fullPath.substringAfter("cake5/") }

    private fun assertFound(marker: LineMarkerInfo<*>, vararg paths: String) {
        assertEquals(CakeIcons.LOGO_PNG.toString(), marker.icon.toString())
        assertEquals(paths.toSet(), markerTargets(marker))
    }

    // The path under a templates directory

    fun `test a name without a slash is under the controller's directory in the plugin then the app`() {
        assertEquals(
            listOf("plugins/Blog/templates/Pages/view_all.php", "templates/Pages/view_all.php"),
            creates(controller("Pages", body = "\$this->render('Blog.viewAll');"), "Blog.viewAll")
        )
    }

    fun `test a name without a slash is under a template path, then the controller's directory`() {
        val file = controller("Pages", body = "\$this->viewBuilder()->setTemplatePath('Gadgets');\n\$this->viewBuilder()->setTemplate('Blog.viewAll');")
        assertEquals(
            listOf(
                "plugins/Blog/templates/Gadgets/view_all.php", "templates/Gadgets/view_all.php",
                "plugins/Blog/templates/Pages/view_all.php", "templates/Pages/view_all.php",
            ),
            creates(file, "Blog.viewAll")
        )
    }

    fun `test a name without a slash is under the routing prefix`() {
        assertEquals(
            listOf("plugins/Blog/templates/Admin/Pages/view_all.php", "templates/Admin/Pages/view_all.php"),
            creates(controller("Pages", namespace = "App\\Controller\\Admin", directory = "$controllerDirectory/Admin", body = "\$this->render('Blog.viewAll');"), "Blog.viewAll")
        )
    }

    fun `test a name with a slash is under the templates root`() {
        assertEquals(
            listOf("plugins/Blog/templates/Sub/viewAll.php", "templates/Sub/viewAll.php"),
            creates(controller("Pages", body = "\$this->render('Blog.Sub/viewAll');"), "Blog.Sub/viewAll")
        )
    }

    fun `test a name with a slash given to setTemplate is under the templates root`() {
        assertEquals(
            listOf("plugins/Blog/templates/Sub/viewAll.php", "templates/Sub/viewAll.php"),
            creates(controller("Pages", body = "\$this->viewBuilder()->setTemplate('Blog.Sub/viewAll');"), "Blog.Sub/viewAll")
        )
    }

    fun `test a name with a slash is under a template path, then the templates root`() {
        val file = controller("Pages", body = "\$this->viewBuilder()->setTemplatePath('Gadgets');\n\$this->render('Blog.Sub/viewAll');")
        assertEquals(
            listOf(
                "plugins/Blog/templates/Gadgets/Sub/viewAll.php", "templates/Gadgets/Sub/viewAll.php",
                "plugins/Blog/templates/Sub/viewAll.php", "templates/Sub/viewAll.php",
            ),
            creates(file, "Blog.Sub/viewAll")
        )
    }

    fun `test a name with a slash under a template path of the controller's name is under the templates root`() {
        val file = controller("Pages", body = "\$this->viewBuilder()->setTemplatePath('Pages');\n\$this->render('Blog.Sub/viewAll');")
        assertEquals(
            listOf("plugins/Blog/templates/Sub/viewAll.php", "templates/Sub/viewAll.php"),
            creates(file, "Blog.Sub/viewAll")
        )
    }

    fun `test a template path with a trailing slash is not the controller's name`() {
        val file = controller("Pages", body = "\$this->viewBuilder()->setTemplatePath('Pages/');\n\$this->render('Blog.Sub/viewAll');")
        assertEquals(
            listOf(
                "plugins/Blog/templates/Pages/Sub/viewAll.php", "templates/Pages/Sub/viewAll.php",
                "plugins/Blog/templates/Sub/viewAll.php", "templates/Sub/viewAll.php",
            ),
            creates(file, "Blog.Sub/viewAll")
        )
    }

    fun `test a name with a slash under a routing prefix is under the prefixed directory`() {
        assertEquals(
            listOf("plugins/Blog/templates/Admin/Pages/Sub/viewAll.php", "templates/Admin/Pages/Sub/viewAll.php"),
            creates(controller("Pages", namespace = "App\\Controller\\Admin", directory = "$controllerDirectory/Admin", body = "\$this->render('Blog.Sub/viewAll');"), "Blog.Sub/viewAll")
        )
    }

    fun `test a name with a slash in a cell is under the cell's directory`() {
        val file = cell("Lamp", "public function display() { \$this->viewBuilder()->setTemplate('Blog.Sub/viewAll'); }")
        assertEquals(
            listOf("plugins/Blog/templates/cell/Lamp/Sub/viewAll.php", "templates/cell/Lamp/Sub/viewAll.php"),
            creates(file, "Blog.Sub/viewAll")
        )
    }

    fun `test a slash after the prefix is under the templates root whatever the template path`() {
        val file = controller("Pages", body = "\$this->viewBuilder()->setTemplatePath('Gadgets');\n\$this->render('Blog./Sub/viewAll');")
        assertEquals(
            listOf("plugins/Blog/templates/Sub/viewAll.php", "templates/Sub/viewAll.php"),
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
        assertEquals("plugins/Blog/templates/First/early.php", creates(file, "Blog.early").first())
        assertEquals("plugins/Blog/templates/Second/late.php", creates(file, "Blog.late").first())
    }

    // The marker

    fun `test the marker finds the plugin's template`() {
        template("Pages/other", directory = blog)
        val file = controller("Pages", body = "\$this->render('Blog.other');")
        assertFound(callMarker(file), "plugins/Blog/templates/Pages/other.php")
        assertTrue("plugins/Blog/templates/Pages/other.php" in markerTargets(methodMarker(file)))
    }

    fun `test the marker finds the app's template when the plugin lacks it`() {
        template("Pages/other")
        val file = controller("Pages", body = "\$this->render('Blog.other');")
        assertFound(callMarker(file), "templates/Pages/other.php")
        assertTrue("templates/Pages/other.php" in markerTargets(methodMarker(file)))
    }

    fun `test the marker finds the template in the app's override directory`() {
        template("plugin/Blog/Pages/other")
        val file = controller("Pages", body = "\$this->viewBuilder()->setTemplate('Blog.other');")
        assertFound(callMarker(file), "templates/plugin/Blog/Pages/other.php")
        assertTrue("templates/plugin/Blog/Pages/other.php" in markerTargets(methodMarker(file)))
    }

    fun `test the marker finds a theme's template`() {
        updateSettings { themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/Dark")) }
        template("Pages/other", directory = dark)
        val file = controller("Pages", body = "\$this->render('Blog.other');")
        assertFound(callMarker(file), "plugins/Dark/templates/Pages/other.php")
        assertTrue("plugins/Dark/templates/Pages/other.php" in markerTargets(methodMarker(file)))
    }

    fun `test the marker of a missing prefixed name offers the plugin and the app`() {
        val file = controller("Pages", body = "\$this->render('Blog.other');")
        val call = callMarker(file)
        assertEquals(AllIcons.Actions.AddFile.toString(), call.icon.toString())
        assertEquals(listOf("plugins/Blog/templates/Pages/other.php", "templates/Pages/other.php"), markerCreates(call))
        assertContainsElements(markerCreates(methodMarker(file)), "plugins/Blog/templates/Pages/other.php", "templates/Pages/other.php")
    }

    fun `test the marker of an action with a prefixed and an unprefixed name has the files of both`() {
        template("Pages/other", directory = blog)
        template("Pages/plain")
        val file = controller("Pages", body = "\$this->render(\$wide ? 'Blog.other' : 'plain');")
        assertEquals(setOf("plugins/Blog/templates/Pages/other.php", "templates/Pages/plain.php"), markerTargets(methodMarker(file)))
    }

    fun `test the marker of a template path with a trailing slash goes under it`() {
        template("Pages/Sub/viewAll", directory = blog)
        val file = controller("Pages", body = "\$this->viewBuilder()->setTemplatePath('Pages/');\n\$this->render('Blog.Sub/viewAll');")
        assertFound(callMarker(file), "plugins/Blog/templates/Pages/Sub/viewAll.php")
    }

    fun `test the marker of a name with a slash under a routing prefix goes under the prefixed directory`() {
        template("Admin/Pages/Sub/viewAll", directory = blog)
        template("Sub/viewAll", directory = blog)
        assertFound(callMarker(controller("Pages", namespace = "App\\Controller\\Admin", directory = "$controllerDirectory/Admin", body = "\$this->render('Blog.Sub/viewAll');")), "plugins/Blog/templates/Admin/Pages/Sub/viewAll.php")
    }

    fun `test the marker of a name with a slash in a cell goes under the cell's directory`() {
        template("cell/Lamp/Sub/viewAll", directory = blog)
        template("Sub/viewAll", directory = blog)
        val file = cell("Lamp", "public function display() { \$this->viewBuilder()->setTemplate('Blog.Sub/viewAll'); }")
        assertFound(callMarker(file), "plugins/Blog/templates/cell/Lamp/Sub/viewAll.php")
    }

    // Data views

    fun `test the popup of a prefixed name offers its data views after the controller's directory`() {
        assertEquals(
            listOf(
                "plugins/Blog/templates/Pages/json/other.php", "templates/Pages/json/other.php",
                "plugins/Blog/templates/Pages/xml/other.php", "templates/Pages/xml/other.php",
            ),
            markerDataViews(callMarker(controller("Pages", body = "\$this->render('Blog.other');")))
        )
    }

    fun `test the popup of a name with a slash at the templates root offers its data views first`() {
        assertEquals(
            listOf(
                "plugins/Blog/templates/json/Sub/viewAll.php", "templates/json/Sub/viewAll.php",
                "plugins/Blog/templates/xml/Sub/viewAll.php", "templates/xml/Sub/viewAll.php",
            ),
            markerDataViews(callMarker(controller("Pages", body = "\$this->render('Blog.Sub/viewAll');")))
        )
    }

    fun `test the popup of a name with a slash after the prefix offers no data views`() {
        assertEmpty(markerDataViews(callMarker(controller("Pages", body = "\$this->render('Blog./Sub/viewAll');"))))
    }

    fun `test the plugin's data view is a target of the marker`() {
        template("Pages/json/other", directory = blog)
        assertFound(callMarker(controller("Pages", body = "\$this->render('Blog.other');")), "plugins/Blog/templates/Pages/json/other.php")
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
        val opened = FileEditorManager.getInstance(project).openFiles.map { it.path.substringAfter("/cake5/") }
        assertContainsElements(opened, "plugins/Blog/templates/Pages/other.php")
    }

    // Goto declaration

    private fun declarations(file: PsiFile, literal: String): List<String> {
        configure(file)
        myFixture.editor.caretModel.moveToOffset(myFixture.file.text.indexOf("'$literal'") + 1)
        return gotoDeclarationHandlerTargets(TemplateGotoDeclarationHandler()).orEmpty()
            .mapNotNull { (it as? PsiFile)?.virtualFile?.path?.substringAfter("/cake5/") }
    }

    fun `test goto declaration goes to the plugin's template, its override and the app's`() {
        template("Pages/other", directory = blog)
        template("plugin/Blog/Pages/other")
        template("Pages/other")
        assertEquals(
            listOf("templates/plugin/Blog/Pages/other.php", "plugins/Blog/templates/Pages/other.php", "templates/Pages/other.php"),
            declarations(controller("Pages", body = "\$this->render('Blog.other');"), "Blog.other")
        )
    }

    fun `test goto declaration goes to a theme's template`() {
        updateSettings { themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/Dark")) }
        template("Pages/other", directory = dark)
        assertEquals(
            listOf("plugins/Dark/templates/Pages/other.php"),
            declarations(controller("Pages", body = "\$this->viewBuilder()->setTemplate('Blog.other');"), "Blog.other")
        )
    }

    fun `test goto declaration of a name with a slash goes to the plugin's root`() {
        template("Sub/viewAll", directory = blog)
        template("Pages/Sub/viewAll", directory = blog)
        assertEquals(
            listOf("plugins/Blog/templates/Sub/viewAll.php"),
            declarations(controller("Pages", body = "\$this->render('Blog.Sub/viewAll');"), "Blog.Sub/viewAll")
        )
    }

    fun `test goto declaration on the path of a chained setTemplatePath goes under that path only`() {
        template("Gadgets/other", directory = blog)
        template("Pages/other", directory = blog)
        val file = controller("Pages", body = "\$this->viewBuilder()->setTemplatePath('Gadgets')->setTemplate('Blog.other');")
        assertEquals(listOf("plugins/Blog/templates/Gadgets/other.php"), declarations(file, "Gadgets"))
    }

    // The inspection

    fun `test a missing prefixed name is reported with the plugin and the app in its fix`() {
        val file = controller("Pages", body = "\$this->render('Blog.other');")
        assertEquals(listOf("'Blog.other'"), warned(file))
        val literal = PsiTreeUtil.findChildrenOfType(file, com.jetbrains.php.lang.psi.elements.StringLiteralExpression::class.java)
            .first { it.contents == "Blog.other" }
        assertEquals(
            listOf("plugins/Blog/templates/Pages/other.php", "templates/Pages/other.php"),
            MissingViewFile.of(literal)!!.createActions().map { it.destinationPath.substringAfter("cake5/") }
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
        template("plugin/Blog/Pages/other")
        assertEmpty(warned(controller("Pages", body = "\$this->viewBuilder()->setTemplate('Blog.other');")))
    }

    fun `test a prefixed name in a theme is not reported`() {
        updateSettings { themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/Dark")) }
        template("Pages/other", directory = dark)
        assertEmpty(warned(controller("Pages", body = "\$this->render('Blog.other');")))
    }

    fun `test a prefixed name in a theme's override directory is not reported`() {
        updateSettings { themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/Dark")) }
        template("plugin/Blog/Pages/other", directory = dark)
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
        template("plugin/Blog/Pages/other")
        template("Pages/other")
        assertEquals(
            listOf("templates/plugin/Blog/Pages/other.php", "plugins/Blog/templates/Pages/other.php", "templates/Pages/other.php"),
            targets(controller("Pages", body = "\$this->render('Blog.other');"))
        )
    }

    fun `test a theme's override directory for the plugin comes before the theme`() {
        updateSettings { themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/Dark")) }
        template("Pages/other", directory = dark)
        template("plugin/Blog/Pages/other", directory = dark)
        assertEquals(
            listOf("plugins/Dark/templates/plugin/Blog/Pages/other.php", "plugins/Dark/templates/Pages/other.php"),
            targets(controller("Pages", body = "\$this->render('Blog.other');"))
        )
    }

    // The fallback to the other plugins

    fun `test a prefixed name only a theme in the plugin settings has is found`() {
        configurePlugin(CakeThreePluginConfig(pluginName = "Dark", namespace = "\\Dark", pluginPath = "plugins/Dark"))
        template("Pages/other", directory = dark)
        val file = controller("Pages", body = "\$this->render('Blog.other');")
        assertEquals(listOf("plugins/Dark/templates/Pages/other.php"), targets(file))
        assertEmpty(warned(file))
    }

    fun `test a prefixed name only a theme in the plugin settings has in its override directory is found`() {
        configurePlugin(CakeThreePluginConfig(pluginName = "Dark", namespace = "\\Dark", pluginPath = "plugins/Dark"))
        template("plugin/Blog/Pages/other", directory = dark)
        assertEquals(listOf("plugins/Dark/templates/plugin/Blog/Pages/other.php"), targets(controller("Pages", body = "\$this->render('Blog.other');")))
    }

    fun `test a prefixed name the plugin has is not looked for in the other plugins`() {
        configurePlugin(CakeThreePluginConfig(pluginName = "Dark", namespace = "\\Dark", pluginPath = "plugins/Dark"))
        template("Pages/other", directory = dark)
        template("Pages/other", directory = blog)
        val file = controller("Pages", body = "\$this->render('Blog.other');")
        assertEquals(listOf("plugins/Blog/templates/Pages/other.php"), targets(file))
        assertFalse(creates(file).any { it.startsWith("plugins/Dark") })
    }

    fun `test another plugin's name in a plugin controller is not looked for in the controller's plugin`() {
        configurePlugin(CakeThreePluginConfig(pluginName = "Other", namespace = "\\Other", pluginPath = "plugins/Other"))
        template("Pages/x", directory = blog)
        val file = controller("Pages", namespace = "Blog\\Controller", directory = "cake5/plugins/Blog/src/Controller", body = "\$this->render('Other.x');")
        assertEmpty(targets(file, "Other.x"))
        assertEquals(listOf("'Other.x'"), warned(file))
    }

    fun `test another plugin's name in a plugin cell is not looked for in the cell's plugin`() {
        configurePlugin(CakeThreePluginConfig(pluginName = "Other", namespace = "\\Other", pluginPath = "plugins/Other"))
        template("cell/Lamp/x", directory = blog)
        val file = sourceClass("View/Cell/LampCell", "public function display() { \$this->viewBuilder()->setTemplate('Other.x'); }",
            parent = "\\Cake\\View\\Cell", source = "cake5/plugins/Blog/src", namespace = "Blog")
        assertEmpty(targets(file, "Other.x"))
        assertEquals(listOf("'Other.x'"), warned(file))
    }

    fun `test a prefixed element in a plugin's view file reaches that plugin's override directory for the prefix`() {
        configurePlugin(CakeThreePluginConfig(pluginName = "Dark", namespace = "\\Dark", pluginPath = "plugins/Dark"))
        template("plugin/Blog/element/sidebar", directory = dark)
        assertEmpty(warned(template("Pages/index", "echo \$this->element('Blog.sidebar');", directory = dark)))
    }

    // Themes in a view file

    fun `test a prefixed element only a theme has is found`() {
        updateSettings { themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/Dark")) }
        template("element/sidebar", directory = dark)
        assertEmpty(warned(template("Pages/index", "echo \$this->element('Blog.sidebar');")))
    }

    fun `test a prefixed element in a theme's override directory for the plugin is found`() {
        updateSettings { themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/Dark")) }
        template("plugin/Blog/element/sidebar", directory = dark)
        assertEmpty(warned(template("Pages/index", "echo \$this->element('Blog.sidebar');")))
    }

    fun `test a prefixed render in a view file only a theme has is found`() {
        updateSettings { themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/Dark")) }
        template("Pages/other", directory = dark)
        assertEmpty(warned(template("Pages/index", "echo \$this->render('Blog.other');")))
    }

    fun `test a plugin cell's template only a theme has is found`() {
        updateSettings { themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/Dark")) }
        template("cell/Lamp/display", directory = dark)
        val caller = template("Pages/index", "echo \$this->cell('Blog.Lamp');")
        val files = cellCallResolution(project, settings, caller.virtualFile, parseCellName("Blog.Lamp")!!, "cell/Lamp/display")!!
            .files(project).map { it.virtualFile.path.substringAfter("/cake5/") }
        assertEquals(listOf("plugins/Dark/templates/cell/Lamp/display.php"), files)
    }

    fun `test the plugin's element comes before the theme's`() {
        updateSettings { themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/Dark")) }
        template("element/sidebar", directory = dark)
        template("element/sidebar", directory = blog)
        val caller = template("Pages/index", "echo \$this->element('Blog.sidebar');")
        val files = viewCallResolution(project, settings, caller.virtualFile, "element", "Blog.sidebar")!!
            .files(project).map { it.virtualFile.path.substringAfter("/cake5/") }
        assertEquals(listOf("plugins/Blog/templates/element/sidebar.php", "plugins/Dark/templates/element/sidebar.php"), files)
    }

    // The index

    fun `test the plugin's template is linked to a setTemplate of a prefixed name`() {
        controller("Pages", body = "\$this->viewBuilder()->setTemplate('Blog.other');")
        assertEquals(setOf("src5/Controller/PagesController.php"), referringPaths(template("Pages/other", directory = blog)))
    }

    fun `test the plugin's template is linked to a setTemplate under a template path`() {
        controller("Pages", body = "\$this->viewBuilder()->setTemplatePath('Gadgets');\n\$this->viewBuilder()->setTemplate('Blog.other');")
        assertEquals(setOf("src5/Controller/PagesController.php"), referringPaths(template("Gadgets/other", directory = blog)))
    }

    fun `test the plugin's template at the root is linked to a name with a slash`() {
        controller("Pages", body = "\$this->render('Blog.Sub/viewAll');")
        assertEquals(setOf("src5/Controller/PagesController.php"), referringPaths(template("Sub/viewAll", directory = blog)))
        assertEmpty(referringPaths(template("Pages/Sub/viewAll", directory = blog)))
    }

    fun `test the plugin's template and the app's override of it are both linked`() {
        controller("Pages", body = "\$this->viewBuilder()->setTemplate('Blog.other');\n\$this->render('Blog.another');")
        val pluginOther = template("Pages/other", directory = blog)
        val overrideOther = template("plugin/Blog/Pages/other")
        val pluginAnother = template("Pages/another", directory = blog)
        val overrideAnother = template("plugin/Blog/Pages/another")
        for (file in listOf(pluginOther, overrideOther, pluginAnother, overrideAnother)) {
            assertEquals(setOf("src5/Controller/PagesController.php"), referringPaths(file))
        }
    }

    fun `test a template path with a trailing slash links the template under it`() {
        controller("Pages", body = "\$this->viewBuilder()->setTemplatePath('Pages/');\n\$this->render('Blog.Sub/viewAll');")
        assertEquals(setOf("src5/Controller/PagesController.php"), referringPaths(template("Pages/Sub/viewAll", directory = blog)))
    }

    fun `test a name with a slash under a routing prefix links the template under the prefixed directory`() {
        controller("Pages", namespace = "App\\Controller\\Admin", directory = "$controllerDirectory/Admin", body = "\$this->render('Blog.Sub/viewAll');")
        assertEquals(setOf("src5/Controller/Admin/PagesController.php"), referringPaths(template("Admin/Pages/Sub/viewAll", directory = blog)))
        assertEmpty(referringPaths(template("Sub/viewAll", directory = blog)))
    }

    fun `test a name with a slash in a cell links the template under the cell's directory`() {
        cell("Lamp", "public function display() { \$this->viewBuilder()->setTemplate('Blog.Sub/viewAll'); }")
        assertEquals(setOf("src5/View/Cell/LampCell.php"), referringPaths(template("cell/Lamp/Sub/viewAll", directory = blog)))
    }
}
