package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.test.ViewNavigation
import com.daveme.chocolateCakePHP.view.template.MissingViewFileInspection
import com.daveme.chocolateCakePHP.view.template.RenderingControllers
import com.daveme.chocolateCakePHP.view.template.TemplateGotoDeclarationHandler
import com.intellij.codeInsight.daemon.LineMarkerInfo
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.psi.PsiFile

/**
 * A data view of a template name with a slash is in the subdirectory CakePHP renders it from: after
 * the template path, and before the whole name.
 */
class DataViewSlashNameTest : Cake3BaseTestCase() {

    private val blog = "cake3/plugins/Blog/src/Template"
    private val widgets = "\\App\\Controller\\WidgetsController"
    private val renderSub = "\$this->render('Sub/viewAll');"
    private val underGadgets = "\$this->viewBuilder()->setTemplatePath('Gadgets');\n"
    private val navigation by lazy { ViewNavigation(myFixture) }

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake3/src/Controller/AppController.php")
        writeFile("$templatesDirectory/.keep", "")
        writeFile("$blog/.keep", "")
        configurePlugin(CakeThreeAndLaterPluginConfig(pluginName = "Blog", namespace = "\\Blog", pluginPath = "plugins/Blog"))
        myFixture.enableInspections(MissingViewFileInspection())
    }

    private fun blogController(body: String): PsiFile =
        controller("Articles", body = body, namespace = "Blog\\Controller", directory = "cake3/plugins/Blog/src/Controller")

    private fun path(template: String): String = fixturePath("$templatesDirectory/$template.$templateExtension")

    private fun controllerPath(name: String): String = fixturePath("$controllerDirectory/${name}Controller.php")

    private fun controllers(file: PsiFile): List<String> = RenderingControllers.of(project, viewFile(file))

    private fun dataViews(marker: LineMarkerInfo<*>): List<String> =
        viewPopup(marker).dataViews.map { fixturePath(it.fullPath) }

    private fun goto(file: PsiFile, name: String = "Sub/viewAll") = gotoPathsAt(TemplateGotoDeclarationHandler(), file, name)

    private fun warned(file: PsiFile) = highlights(file, HighlightSeverity.WEAK_WARNING, "View file").map { it.first }

    private fun assertNotLinked(file: PsiFile) {
        assertEmpty(referringPaths(file))
        assertEmpty(controllers(file))
        assertEmpty(viewVariablesOf(file))
    }

    // From the controller

    fun `test the marker offers the data views before the whole name`() {
        assertEquals(
            listOf(path("Widgets/json/Sub/viewAll"), path("Widgets/xml/Sub/viewAll")),
            dataViews(callMarker(controller("Widgets", body = renderSub)))
        )
    }

    fun `test the marker offers the data views under each template path`() {
        assertEquals(
            listOf(
                path("Gadgets/json/Sub/viewAll"), path("Widgets/json/Sub/viewAll"),
                path("Gadgets/xml/Sub/viewAll"), path("Widgets/xml/Sub/viewAll"),
            ),
            dataViews(callMarker(controller("Widgets", body = underGadgets + renderSub)))
        )
    }

    fun `test the data view of a name with a parent directory is found from the subdirectory`() {
        template("Widgets/Gadgets/view_all")
        val file = controller("Widgets", body = "\$this->render('../Gadgets/view_all');")
        assertEquals(listOf(path("Widgets/Gadgets/view_all")), dataViews(callMarker(file)).distinct())
        assertEquals(listOf(path("Widgets/Gadgets/view_all")), markerTargets(callMarker(file)))
    }

    fun `test the action's marker offers the data views of every name`() {
        assertEquals(
            listOf(
                path("Widgets/json/index"), path("Widgets/json/Sub/viewAll"),
                path("Widgets/xml/index"), path("Widgets/xml/Sub/viewAll"),
            ),
            dataViews(methodMarker(controller("Widgets", body = renderSub)))
        )
    }

    fun `test the markers of the call and the action go to the data view`() {
        template("Widgets/json/Sub/viewAll")
        template("Widgets/Sub/json/viewAll")
        val file = controller("Widgets", body = renderSub)
        assertEquals(listOf(path("Widgets/json/Sub/viewAll")), markerTargets(callMarker(file)))
        assertEquals(listOf(path("Widgets/json/Sub/viewAll")), markerTargets(methodMarker(file)))
    }

    fun `test the marker goes to the data view under a template path`() {
        template("Gadgets/json/Sub/viewAll")
        val file = controller("Widgets", body = underGadgets + renderSub)
        assertEquals(listOf(path("Gadgets/json/Sub/viewAll")), markerTargets(callMarker(file)))
    }

    fun `test the data view of a plugin's name under a template path is after the path`() {
        val views = dataViews(callMarker(blogController(underGadgets + renderSub)))
        assertEquals(
            listOf(
                "plugins/Blog/src/Template/Gadgets/json/Sub/viewAll.ctp", "src/Template/Gadgets/json/Sub/viewAll.ctp",
                "plugins/Blog/src/Template/json/Sub/viewAll.ctp", "src/Template/json/Sub/viewAll.ctp",
            ),
            views.filter { "/json/" in it }
        )
    }

    fun `test the toggle action goes from the action to the data view`() {
        template("Widgets/json/Sub/viewAll")
        val file = controller("Widgets", body = "\$this->render('Sub/<caret>viewAll');")
        assertEquals(listOf("/Widgets/json/Sub/viewAll.$templateExtension"), navigation.toggledTemplates(file, templatesDirectory))
    }

    fun `test goto declaration goes to the data view`() {
        template("Widgets/json/Sub/viewAll")
        template("Widgets/Sub/json/viewAll")
        assertEquals(listOf(path("Widgets/json/Sub/viewAll")), goto(controller("Widgets", body = renderSub)))
    }

    fun `test goto declaration goes to the data view under a template path`() {
        template("Gadgets/json/Sub/viewAll")
        assertEquals(listOf(path("Gadgets/json/Sub/viewAll")), goto(controller("Widgets", body = underGadgets + renderSub)))
    }

    fun `test a name with only a data view is not reported`() {
        template("Widgets/json/Sub/viewAll")
        assertEmpty(warned(controller("Widgets", body = renderSub)))
    }

    fun `test a name with a data view only in the directory of its last part is reported`() {
        template("Widgets/Sub/json/viewAll")
        assertEquals(listOf("'Sub/viewAll'"), warned(controller("Widgets", body = renderSub)))
    }

    fun `test a name with a leading slash has no data view`() {
        template("Shared/json/other")
        template("json/Shared/other")
        val file = controller("Widgets", body = "\$this->render('/Shared/other');")
        assertEmpty(dataViews(callMarker(file)))
        assertEmpty(markerTargets(callMarker(file)))
        assertEmpty(goto(file, "/Shared/other"))
        assertEquals(listOf("'/Shared/other'"), warned(file))
    }

    // From the data view

    fun `test the data view is linked to the render call`() {
        controller("Widgets", body = "\$this->set('fromAction', 1);\n" + renderSub)
        val file = template("Widgets/json/Sub/viewAll")
        assertEquals(setOf(controllerPath("Widgets")), referringPaths(file))
        assertEquals(listOf(widgets), controllers(file))
        assertEquals(setOf("fromAction"), viewVariablesOf(file))
    }

    fun `test the data view under a template path is linked to the render call`() {
        controller("Widgets", body = "\$this->set('fromAction', 1);\n" + underGadgets + renderSub)
        val file = template("Gadgets/json/Sub/viewAll")
        assertEquals(setOf(controllerPath("Widgets")), referringPaths(file))
        assertEquals(listOf(widgets), controllers(file))
        assertEquals(setOf("fromAction"), viewVariablesOf(file))
    }

    fun `test the data view is linked to setTemplate under a template path`() {
        controller("Widgets", body = "\$this->set('fromAction', 1);\n" +
            "\$this->viewBuilder()->setTemplatePath('Gadgets')->setTemplate('Sub/viewAll');")
        for (directory in listOf("Gadgets", "Widgets")) {
            val file = template("$directory/json/Sub/viewAll")
            assertEquals(setOf(controllerPath("Widgets")), referringPaths(file))
            assertEquals(listOf(widgets), controllers(file))
            assertEquals(setOf("fromAction"), viewVariablesOf(file))
        }
    }

    fun `test the data view of a plugin's name at the templates root is linked to the render call`() {
        blogController("\$this->set('fromAction', 1);\n" + renderSub)
        val file = template("json/Sub/viewAll", directory = blog)
        assertEquals(setOf("plugins/Blog/src/Controller/ArticlesController.php"), referringPaths(file))
        assertEquals(listOf("\\Blog\\Controller\\ArticlesController"), controllers(file))
        assertEquals(setOf("fromAction"), viewVariablesOf(file))
    }

    fun `test the data view completes the variables of the action`() {
        controller("Widgets", body = "\$this->set('firstThing', 1);\n\$this->set('secondThing', 2);\n" + renderSub)
        assertContainsElements(completionsInView("Widgets/json/Sub/viewAll", "echo \$<caret>"), "\$firstThing", "\$secondThing")
    }

    fun `test a file under a leading slash name's data view directory is not linked to it`() {
        controller("Widgets", body = "\$this->set('fromAction', 1);\n\$this->render('/Shared/Sub/other');")
        assertNotLinked(template("Shared/json/Sub/other"))
        assertNotLinked(template("json/Shared/Sub/other"))
    }

    fun `test a directory named for a data view that is not the action's is not linked to it`() {
        controller("Widgets", body = "\$this->set('fromAction', 1);", namespace = "App\\Controller\\Admin", directory = "$controllerDirectory/Admin")
        assertNotLinked(template("Admin/json/Widgets/index"))
        assertEquals(setOf("fromAction"), viewVariablesOf(template("Admin/Widgets/json/index")))
    }

    fun `test an element in a directory named for a data view is not linked to the name without it`() {
        controller("Widgets", body = "\$this->set('fromAction', 1);")
        template("Widgets/index", "echo \$this->element('nav/box');")
        assertNotLinked(template("Element/json/nav/box"))
    }

    // View files

    fun `test a render in a data view goes to the data view of its name`() {
        controller("Widgets", body = "\$this->set('fromAction', 1);")
        template("Widgets/Sub/viewAll")
        val target = template("Widgets/json/Sub/viewAll")
        val calling = template("Widgets/json/index", "\$this->set('fromCaller', 1);\necho " + renderSub)
        assertEquals(listOf(path("Widgets/json/Sub/viewAll")), goto(calling))
        assertEquals(setOf(path("Widgets/json/index")), referringPaths(target))
        assertEquals(listOf(widgets), controllers(target))
        assertEquals(setOf("fromAction", "fromCaller"), viewVariablesOf(target))
    }

    fun `test a render in a template no controller renders does not link the data view`() {
        template("Widgets/index", "\$this->set('fromCaller', 1);\necho " + renderSub)
        assertNotLinked(template("Widgets/json/Sub/viewAll"))
        assertEquals(setOf(path("Widgets/index")), referringPaths(template("Widgets/Sub/viewAll")))
    }

    fun `test a render in a data view no controller renders links the data view`() {
        template("Widgets/json/index", "echo " + renderSub)
        assertEquals(setOf(path("Widgets/json/index")), referringPaths(template("Widgets/json/Sub/viewAll")))
    }

    fun `test a render deeper in the subdirectory does not link the template beside it`() {
        controller("Widgets", body = "\$this->set('fromAction', 1);\n\$this->render('Sub/nestedrender');")
        template("Widgets/json/Sub/nestedrender", "echo \$this->render('sub_dir_other');")
        assertNotLinked(template("Widgets/json/Sub/sub_dir_other"))
    }
}
