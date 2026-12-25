package com.daveme.chocolateCakePHP.test.cake4

import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.view.ViewCallKind
import com.daveme.chocolateCakePHP.view.viewCallResolution
import com.intellij.psi.PsiFile

/**
 * View calls in an app whose root is the project directory.
 */
class RootLevelViewCallResolutionTest : Cake4BaseTestCase() {

    override val controllerDirectory = "src4/Controller"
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
        myFixture.copyFileToProject("cake4/composer.json", "composer.json")
        myFixture.copyFileToProject("cake4/src4/Controller/AppController.php", "src4/Controller/AppController.php")
    }

    private fun creates(file: PsiFile, kind: ViewCallKind, name: String): List<String> =
        viewCallResolution(Settings.getInstance(project), file.virtualFile, kind, name)!!
            .createLocations.map { it.fullPath }

    private fun blogController(name: String = "Articles") =
        controller(name, members = "public function index() {}", namespace = "Blog\\Controller",
            directory = "plugins/Blog/src4/Controller")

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
}
