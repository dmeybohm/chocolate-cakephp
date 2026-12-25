package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.cake.parseCellName
import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.view.ViewCallKind
import com.daveme.chocolateCakePHP.view.cellCallResolution
import com.daveme.chocolateCakePHP.view.viewCallResolution
import com.intellij.psi.PsiFile

/**
 * View calls in an app whose root is the project directory.
 */
class RootLevelViewCallResolutionTest : Cake5BaseTestCase() {

    override val controllerDirectory = "src5/Controller"
    override val templatesDirectory = "templates"

    private val blog = "plugins/Blog/templates"

    override fun setUpTestFiles() {
        updateSettings {
            composerJsonPath = "composer.json"
            pluginConfigs = listOf(
                CakeThreeAndLaterPluginConfig(pluginName = "Shop", namespace = "\\Acme\\Shop", pluginPath = "vendor/acme/shop"),
                CakeThreeAndLaterPluginConfig(pluginName = "Blog", namespace = "\\Blog", pluginPath = "plugins/Blog"),
            )
        }
        myFixture.copyFileToProject("cake5/composer.json", "composer.json")
        myFixture.copyFileToProject("cake5/src5/Controller/AppController.php", "src5/Controller/AppController.php")
    }

    private fun creates(file: PsiFile, kind: ViewCallKind, name: String): List<String> =
        viewCallResolution(Settings.getInstance(project), file.virtualFile, kind, name)!!
            .createLocations.map { it.fullPath }

    private fun cellCreates(file: PsiFile, cell: String, templateKey: String): List<String> =
        cellCallResolution(Settings.getInstance(project), file.virtualFile, parseCellName(cell)!!, templateKey)!!
            .createLocations.map { it.fullPath }

    private fun blogController(name: String = "Articles") =
        controller(name, members = "public function index() {}", namespace = "Blog\\Controller",
            directory = "plugins/Blog/src5/Controller")

    fun `test an element in an app template only app controllers render creates in the app`() {
        controller("Movie", members = "public function index() {}")
        val file = template("Movie/index")
        assertEquals(listOf("templates/element/box.php"), creates(file, ViewCallKind.ELEMENT, "box"))
    }

    fun `test a render in an app template only app controllers render creates in the app`() {
        controller("Movie", members = "public function index() {}")
        val file = template("Movie/index")
        assertEquals(listOf("templates/Movie/other.php"), creates(file, ViewCallKind.RENDER, "other"))
    }

    fun `test an element in a template a plugin controller renders creates in the plugin or the app`() {
        blogController()
        val file = template("Articles/index", directory = blog)
        assertEquals(
            listOf("plugins/Blog/templates/element/box.php", "templates/element/box.php"),
            creates(file, ViewCallKind.ELEMENT, "box")
        )
    }

    fun `test a prefixed element whose plugin has a directory creates in the plugin`() {
        template("element/other", directory = blog)
        val file = template("Movie/index")
        assertEquals(listOf("plugins/Blog/templates/element/box.php"), creates(file, ViewCallKind.ELEMENT, "Blog.box"))
    }

    fun `test a prefixed element whose plugin has no directory creates in the app`() {
        val file = template("Movie/index")
        assertEquals(listOf("templates/element/box.php"), creates(file, ViewCallKind.ELEMENT, "Shop.box"))
    }

    fun `test an app cell creates its template in the app`() {
        val file = template("Movie/index")
        assertEquals(
            listOf("templates/cell/Inventory/display.php"),
            cellCreates(file, "Inventory", "cell/Inventory/display")
        )
    }

    fun `test a plugin cell whose plugin has a directory creates in the plugin or the app`() {
        template("element/other", directory = blog)
        val file = template("Movie/index")
        assertEquals(
            listOf("plugins/Blog/templates/cell/Widget/display.php", "templates/cell/Widget/display.php"),
            cellCreates(file, "Blog.Widget", "cell/Widget/display")
        )
    }
}
