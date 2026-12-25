package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.cell.CellGotoDeclarationHandler
import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.view.MissingViewFileInspection
import com.daveme.chocolateCakePHP.view.TemplateGotoDeclarationHandler
import com.daveme.chocolateCakePHP.view.ViewCallKind
import com.daveme.chocolateCakePHP.view.viewCallResolution
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.psi.PsiFile

/**
 * A template name with `..`, `.` or a double slash is of the template its path comes to.
 */
class TemplateNamePathPartsTest : Cake3BaseTestCase() {

    private val movieController = "src/Controller/MovieController.php"
    private val blog = "cake3/plugins/Blog/src/Template"

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake3/src/Controller/AppController.php")
        writeFile("$templatesDirectory/.keep", "")
        myFixture.enableInspections(MissingViewFileInspection())
    }

    private fun configureBlog() {
        configurePlugin(CakeThreeAndLaterPluginConfig(pluginName = "Blog", namespace = "\\Blog", pluginPath = "plugins/Blog"))
        writeFile("$blog/.keep", "")
    }

    private fun renderResolution(file: PsiFile, name: String) =
        viewCallResolution(Settings.getInstance(project), file.virtualFile, ViewCallKind.RENDER, name)

    private fun warnings(file: PsiFile) = highlights(file, HighlightSeverity.WEAK_WARNING, "View file")

    // Links back from the template

    fun `test render with a parent directory links back`() {
        controller(body = "\$this->set('x', 1);\n\$this->render('../Gadgets/view_all');")
        val target = template("Gadgets/view_all")
        assertEquals(setOf(movieController), referringPaths(target))
        assertEquals(setOf("x"), viewVariablesOf(target))
    }

    fun `test setTemplate with a parent directory links back`() {
        controller(body = "\$this->viewBuilder()->setTemplate('../Gadgets/view_all');")
        assertEquals(setOf(movieController), referringPaths(template("Gadgets/view_all")))
    }

    fun `test a parent directory is taken from a nested template path`() {
        controller(body = "\$this->viewBuilder()->setTemplatePath('Gadgets/Sub');\n\$this->render('../view_all');")
        assertEquals(setOf(movieController), referringPaths(template("Gadgets/view_all")))
    }

    fun `test render with the current directory links back`() {
        controller(body = "\$this->render('./view_all');")
        assertEquals(setOf(movieController), referringPaths(template("Movie/view_all")))
    }

    fun `test a double slash links back`() {
        controller(body = "\$this->viewBuilder()->setTemplate('Sub//viewAll');")
        assertEquals(setOf(movieController), referringPaths(template("Movie/Sub/viewAll")))
    }

    fun `test an element with a parent directory links back with its data`() {
        template("Movie/index", "echo \$this->element('../Gadgets/view_all', ['x' => 1]);")
        val target = template("Gadgets/view_all")
        assertEquals(setOf("src/Template/Movie/index.ctp"), referringPaths(target))
        assertEquals(setOf("x"), viewVariablesOf(target))
    }

    fun `test render in a view file with a parent directory links back`() {
        template("Movie/index", "echo \$this->render('../Gadgets/view_all');")
        assertEquals(setOf("src/Template/Movie/index.ctp"), referringPaths(template("Gadgets/view_all")))
    }

    fun `test render in a view file is not relative to a directory its controller does not render from`() {
        controller("Nesting", body = "\$this->render('/Deep/Shared/outer');")
        template("Deep/Shared/outer", "echo \$this->render('../view_all');")
        assertEmpty(referringPaths(template("Deep/view_all")))
    }

    fun `test a layout with a parent directory links back`() {
        controller(body = "\$this->viewBuilder()->setLayout('../Gadgets/view_all');")
        assertEquals(setOf(movieController), referringPaths(template("Gadgets/view_all")))
    }

    fun `test a name given to a cell's render links back`() {
        cell("Lamp", "public function own() {}")
        template("Movie/index", "echo \$this->cell('Lamp::own')->render('../Sconce/own');")
        assertEquals(setOf("src/Template/Movie/index.ctp"), referringPaths(template("Cell/Sconce/own")))
    }

    // The marker and goto declaration

    fun `test the marker and goto declaration go to the template`() {
        template("Gadgets/view_all")
        val file = controller(body = "\$this->render('../Gadgets/view_all');")
        assertEquals(listOf("src/Template/Gadgets/view_all.ctp"), markerTargets(callMarker(file)))
        assertEquals(
            listOf("src/Template/Gadgets/view_all.ctp"),
            gotoPathsAt(TemplateGotoDeclarationHandler(), file, "../Gadgets/view_all")
        )
    }

    fun `test the marker offers the resolved path`() {
        val file = controller(body = "\$this->render('../Gadgets/nowhere');")
        assertEquals(listOf("src/Template/Gadgets/nowhere.ctp"), markerCreates(callMarker(file)))
    }

    fun `test goto declaration goes to the template of a cell's render`() {
        cell("Lamp", "public function own() {}")
        template("Cell/Sconce/own")
        val file = template("Movie/index", "echo \$this->cell('Lamp::own')->render('../Sconce/own');")
        assertEquals(
            listOf("src/Template/Cell/Sconce/own.ctp"),
            gotoPathsAt(CellGotoDeclarationHandler(), file, "../Sconce/own")
        )
    }

    fun `test a name above the templates directory is of no template`() {
        writeFile("cake3/src/outside/escaped.ctp", "<?php\n")
        val file = controller(body = "\$this->render('../../outside/escaped');")
        assertEmpty(gotoPathsAt(TemplateGotoDeclarationHandler(), file, "../../outside/escaped"))
        assertEmpty(warnings(file))
    }

    fun `test the data view directory comes before a parent directory in a name in a plugin`() {
        configureBlog()
        val marker = callMarker(controller(
            body = "\$this->viewBuilder()->setTemplatePath('Shelf');\n\$this->render('Blog.../Gadgets/view_all');"
        ))
        assertEquals("plugins/Blog/src/Template/Gadgets/view_all.ctp", markerCreates(marker).first())
        assertEquals("plugins/Blog/src/Template/Shelf/Gadgets/view_all.ctp", fixturePath(viewPopup(marker).dataViews.first().fullPath))
    }

    // A render() in a view file of a name in a plugin, which is at the plugin's templates root

    fun `test render in a view file of a name above the plugin's templates directory is of no template`() {
        configureBlog()
        controller(body = "\$this->set('x', 1);")
        val target = template("Gadgets/view_all", directory = blog)
        val file = template("Movie/index", "echo \$this->render('Blog.../Gadgets/view_all');")
        assertNull(renderResolution(file, "Blog.../Gadgets/view_all"))
        assertEmpty(referringPaths(target))
        assertEmpty(viewVariablesOf(target))
    }

    fun `test render in a data view takes a parent directory from the data view directory`() {
        configureBlog()
        controller(body = "")
        template("Gadgets/view_all", directory = blog)
        val file = template("Movie/json/index", "echo \$this->render('Blog.../Gadgets/view_all');")
        assertEquals(
            listOf("plugins/Blog/src/Template/Gadgets/view_all.ctp"),
            renderResolution(file, "Blog.../Gadgets/view_all")!!.files(project).map { fixturePathOf(it) }
        )
    }

    fun `test render in a data view of a name with two parent directories is from the templates root`() {
        controller(body = "")
        template("Gadgets/view_all")
        val file = template("Movie/json/index", "echo \$this->render('../../Gadgets/view_all');")
        assertEquals(
            listOf("src/Template/Gadgets/view_all.ctp"),
            renderResolution(file, "../../Gadgets/view_all")!!.files(project).map { fixturePathOf(it) }
        )
    }

    // The inspection

    fun `test a missing name in a controller is reported by its resolved path`() {
        assertEquals(
            listOf("'../Gadgets/nowhere'" to "View file 'Gadgets/nowhere.ctp' not found"),
            warnings(controller(body = "\$this->render('../Gadgets/nowhere');"))
        )
    }

    fun `test a missing element is reported by its resolved path`() {
        assertEquals(
            listOf("'../Gadgets/nowhere'" to "View file 'Gadgets/nowhere.ctp' not found"),
            warnings(template("Movie/index", "echo \$this->element('../Gadgets/nowhere');"))
        )
    }

    fun `test a missing render in a view file is reported by its resolved path`() {
        assertEquals(
            listOf("'../Gadgets/nowhere'" to "View file 'Gadgets/nowhere.ctp' not found"),
            warnings(template("Movie/index", "echo \$this->render('../Gadgets/nowhere');"))
        )
    }

    fun `test an existing template is not reported`() {
        template("Gadgets/view_all")
        assertEmpty(warnings(controller(body = "\$this->render('../Gadgets/view_all');")))
    }
}
