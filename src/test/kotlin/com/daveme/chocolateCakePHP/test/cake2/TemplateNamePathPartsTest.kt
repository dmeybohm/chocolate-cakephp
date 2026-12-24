package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.core.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.view.template.MissingViewFileInspection
import com.daveme.chocolateCakePHP.view.template.TemplateGotoDeclarationHandler
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.psi.PsiFile

/**
 * A template name with `..` or a double slash is of the template its path comes to, and one that
 * starts with a dot and has a slash is at the templates root, less its first three characters.
 */
class TemplateNamePathPartsTest : Cake2BaseTestCase() {

    private val movieController = "app/Controller/MovieController.php"

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake2/app/Controller/AppController.php")
        writeFile("$templatesDirectory/.keep", "")
        myFixture.enableInspections(MissingViewFileInspection())
    }

    private fun warnings(file: PsiFile) = highlights(file, HighlightSeverity.WEAK_WARNING, "View file")

    // Links back from the template

    fun `test render with a parent directory links back`() {
        controller(body = "\$this->set('x', 1);\n\$this->render('../Gadgets/view_all');")
        val target = template("Gadgets/view_all")
        assertEquals(setOf(movieController), referringPaths(target))
        assertEquals(setOf("x"), viewVariablesOf(target))
    }

    fun `test the view property with a parent directory links back`() {
        controller(body = "\$this->view = '../Gadgets/view_all';")
        assertEquals(setOf(movieController), referringPaths(template("Gadgets/view_all")))
    }

    fun `test a parent directory in a nested directory is the templates root`() {
        controller(namespace = null, directory = "$controllerDirectory/Admin", body = "\$this->render('../view_all');")
        assertEquals(setOf("app/Controller/Admin/MovieController.php"), referringPaths(template("view_all")))
        assertEmpty(referringPaths(template("Admin/view_all")))
    }

    fun `test the current directory loses the first letter of the name`() {
        controller(body = "\$this->render('./view_all');")
        assertEmpty(referringPaths(template("Movie/view_all")))
        assertEquals(setOf(movieController), referringPaths(template("iew_all")))
    }

    fun `test a double slash links back`() {
        controller(body = "\$this->render('Sub//viewAll');")
        assertEquals(setOf(movieController), referringPaths(template("Movie/Sub/viewAll")))
    }

    fun `test an element with a parent directory links back with its data`() {
        template("Movie/index", "echo \$this->element('../Gadgets/view_all', array('x' => 1));")
        val target = template("Gadgets/view_all")
        assertEquals(setOf("app/View/Movie/index.ctp"), referringPaths(target))
        assertEquals(setOf("x"), viewVariablesOf(target))
    }

    fun `test render in a view file links back from the templates root whatever renders it`() {
        controller("Nesting", body = "\$this->render('/Deep/Shared/outer');")
        template("Deep/Shared/outer", "echo \$this->render('../view_all');")
        assertEquals(setOf("app/View/Deep/Shared/outer.ctp"), referringPaths(template("view_all")))
        assertEmpty(referringPaths(template("Deep/view_all")))
    }

    fun `test render in a view file of a name in a plugin links back from the plugin's templates root`() {
        configurePlugin(CakeTwoPluginConfig(pluginName = "Blog", pluginPath = "app/Plugin/Blog"))
        controller(body = "")
        template("Movie/index", "echo \$this->render('Blog.../Gadgets/view_all');")
        val target = template("Gadgets/view_all", directory = "cake2/app/Plugin/Blog/View")
        assertEquals(setOf("app/View/Movie/index.ctp"), referringPaths(target))
    }

    fun `test a layout with a parent directory links back`() {
        controller(body = "\$this->layout = '../Gadgets/view_all';")
        assertEquals(setOf(movieController), referringPaths(template("Gadgets/view_all")))
    }

    // The marker and goto declaration

    fun `test the marker and goto declaration go to the template`() {
        template("Gadgets/view_all")
        val file = controller(body = "\$this->render('../Gadgets/view_all');")
        assertEquals(listOf("app/View/Gadgets/view_all.ctp"), markerTargets(callMarker(file)))
        assertEquals(
            listOf("app/View/Gadgets/view_all.ctp"),
            gotoPathsAt(TemplateGotoDeclarationHandler(), file, "../Gadgets/view_all")
        )
    }

    fun `test a name above the templates directory is of no template`() {
        writeFile("cake2/app/outside/escaped.ctp", "<?php\n")
        val file = controller(body = "\$this->render('../../outside/escaped');")
        assertEmpty(gotoPathsAt(TemplateGotoDeclarationHandler(), file, "../../outside/escaped"))
        assertEmpty(warnings(file))
    }

    // The inspection

    fun `test a missing name in a controller is reported by its path from the templates root`() {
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

    fun `test a missing render in an element is reported by its path from the templates root`() {
        assertEquals(
            listOf("'../Gadgets/nowhere'" to "View file 'Gadgets/nowhere.ctp' not found"),
            warnings(template("Elements/box", "echo \$this->render('../Gadgets/nowhere');"))
        )
    }
}
