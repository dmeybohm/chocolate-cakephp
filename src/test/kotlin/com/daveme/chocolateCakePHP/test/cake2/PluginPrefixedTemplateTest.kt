package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.controller.ControllerMethodLineMarker
import com.daveme.chocolateCakePHP.controller.ControllerTemplateName
import com.daveme.chocolateCakePHP.controller.NavigateToViewPopupHandler
import com.daveme.chocolateCakePHP.controller.controllerTemplateNames
import com.daveme.chocolateCakePHP.view.MissingViewFileInspection
import com.daveme.chocolateCakePHP.view.TemplateGotoDeclarationHandler
import com.daveme.chocolateCakePHP.view.directReferencesTo
import com.daveme.chocolateCakePHP.view.viewFileOf
import com.intellij.codeInsight.daemon.LineMarkerInfo
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.AssignmentExpression
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.Variable

/**
 * A template name with a plugin prefix, given in a controller, is looked up where CakePHP 2
 * renders it from.
 */
class PluginPrefixedTemplateTest : Cake2BaseTestCase() {

    private val blog = "cake2/app/Plugin/Blog/View"
    private val dark = "cake2/app/View/Themed/Dark"

    private val settings get() = Settings.getInstance(project)

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake2/app/Controller/AppController.php")
        writeFile("$templatesDirectory/.keep", "")
        writeFile("$blog/.keep", "")
        configurePlugin(CakeTwoPluginConfig(pluginName = "Blog", pluginPath = "app/Plugin/Blog"))
        myFixture.enableInspections(MissingViewFileInspection())
    }

    private fun lookedUp(file: PsiFile, name: String): ControllerTemplateName {
        val calls: List<PsiElement> =
            PsiTreeUtil.findChildrenOfType(file, MethodReference::class.java).filter { it.name == "render" } +
                PsiTreeUtil.findChildrenOfType(file, AssignmentExpression::class.java)
        return calls.flatMap { controllerTemplateNames(project, settings, it) }.first { it.literal.name == name }
    }

    private fun creates(file: PsiFile, name: String): List<String> =
        lookedUp(file, name).createPaths.map { it.fullPath.substringAfter("cake2/") }

    private fun warned(file: PsiFile): List<String> {
        configure(file)
        return myFixture.doHighlighting(HighlightSeverity.WEAK_WARNING)
            .filter { it.description?.startsWith("View file") == true }
            .map { it.text }
    }

    private fun referringPaths(file: PsiFile): Set<String> =
        directReferencesTo(project, settings, viewFileOf(project, settings, file.virtualFile)!!)
            .map { it.path.substringAfter("/cake2/") }.toSet()

    // The marker on the call that starts with the last \$this in the file:
    private fun callMarker(file: PsiFile): LineMarkerInfo<*> {
        val variable = PsiTreeUtil.findChildrenOfType(file, Variable::class.java).last { it.name == "this" }
        return calculateLineMarkers(variable.firstChild, ControllerMethodLineMarker::class).single()
    }

    private fun markerDataViews(marker: LineMarkerInfo<*>): List<String> =
        (marker.navigationHandler as NavigateToViewPopupHandler).allViewPaths.dataViewPaths.map { it.fullPath.substringAfter("cake2/") }

    private fun declarations(file: PsiFile, literal: String): List<String> {
        configure(file)
        myFixture.editor.caretModel.moveToOffset(myFixture.file.text.indexOf("'$literal'") + 1)
        return gotoDeclarationHandlerTargets(TemplateGotoDeclarationHandler()).orEmpty()
            .mapNotNull { (it as? PsiFile)?.virtualFile?.path?.substringAfter("/cake2/") }
    }

    // The path under a templates directory

    fun `test a name without a slash is under the controller's directory in the plugin then the app`() {
        assertEquals(
            listOf("app/Plugin/Blog/View/Pages/view_all.ctp", "app/View/Pages/view_all.ctp"),
            creates(controller("Pages", body = "\$this->render('Blog.viewAll');"), "Blog.viewAll")
        )
    }

    fun `test a view property with a prefix is under the controller's directory`() {
        assertEquals(
            listOf("app/Plugin/Blog/View/Pages/other.ctp", "app/View/Pages/other.ctp"),
            creates(controller("Pages", body = "\$this->view = 'Blog.other';"), "Blog.other")
        )
    }

    fun `test a view property with a prefix and a slash is under the templates root`() {
        assertEquals(
            listOf("app/Plugin/Blog/View/Sub/viewAll.ctp", "app/View/Sub/viewAll.ctp"),
            creates(controller("Pages", body = "\$this->view = 'Blog.Sub/viewAll';"), "Blog.Sub/viewAll")
        )
    }

    fun `test a name with a slash in a prefixed action is under the templates root`() {
        val file = controller("Pages", action = "admin_index", body = "\$this->render('Blog.Sub/viewAll');")
        assertEquals(
            listOf("app/Plugin/Blog/View/Sub/viewAll.ctp", "app/View/Sub/viewAll.ctp"),
            creates(file, "Blog.Sub/viewAll")
        )
    }

    // The inspection

    fun `test a missing prefixed name is reported`() {
        assertEquals(listOf("'Blog.other'"), warned(controller("Pages", body = "\$this->render('Blog.other');")))
    }

    fun `test a prefixed name in the plugin is not reported`() {
        template("Pages/other", directory = blog)
        assertEmpty(warned(controller("Pages", body = "\$this->render('Blog.other');")))
    }

    fun `test a prefixed name in the app's override directory is not reported`() {
        template("Plugin/Blog/Pages/other")
        assertEmpty(warned(controller("Pages", body = "\$this->render('Blog.other');")))
    }

    fun `test a prefixed name in a theme is not reported`() {
        template("Pages/other", directory = dark)
        assertEmpty(warned(controller("Pages", body = "\$this->render('Blog.other');")))
    }

    fun `test a prefixed name in a theme's override directory is not reported`() {
        template("Plugin/Blog/Pages/other", directory = dark)
        assertEmpty(warned(controller("Pages", body = "\$this->render('Blog.other');")))
    }

    // Data views

    fun `test the popup of a prefixed name offers its data views after the controller's directory`() {
        assertEquals(
            listOf(
                "app/Plugin/Blog/View/Pages/json/other.ctp", "app/View/Pages/json/other.ctp",
                "app/Plugin/Blog/View/Pages/xml/other.ctp", "app/View/Pages/xml/other.ctp",
            ),
            markerDataViews(callMarker(controller("Pages", body = "\$this->render('Blog.other');")))
        )
    }

    fun `test the popup of a name with a slash at the templates root offers no data views`() {
        assertEmpty(markerDataViews(callMarker(controller("Pages", body = "\$this->render('Blog.Sub/viewAll');"))))
    }

    // Goto declaration and the index

    fun `test goto declaration goes to the plugin's template`() {
        template("Pages/other", directory = blog)
        assertEquals(
            listOf("app/Plugin/Blog/View/Pages/other.ctp"),
            declarations(controller("Pages", body = "\$this->view = 'Blog.other';"), "Blog.other")
        )
    }

    fun `test the plugin's template is linked to a view property with a prefix`() {
        controller("Pages", body = "\$this->view = 'Blog.other';")
        assertEquals(setOf("app/Controller/PagesController.php"), referringPaths(template("Pages/other", directory = blog)))
    }

    fun `test the plugin's template at the root is linked to a name with a slash`() {
        controller("Pages", body = "\$this->render('Blog.Sub/viewAll');")
        assertEquals(setOf("app/Controller/PagesController.php"), referringPaths(template("Sub/viewAll", directory = blog)))
        assertEmpty(referringPaths(template("Pages/Sub/viewAll", directory = blog)))
    }
}
