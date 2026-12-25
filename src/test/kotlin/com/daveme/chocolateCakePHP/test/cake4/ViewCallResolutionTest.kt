package com.daveme.chocolateCakePHP.test.cake4

import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.view.ViewCallKind
import com.daveme.chocolateCakePHP.view.ViewCallResolution
import com.daveme.chocolateCakePHP.view.viewCallResolution
import com.intellij.psi.PsiFile

class ViewCallResolutionTest : Cake4BaseTestCase() {

    private val blog = "cake4/plugins/Blog/templates"

    override fun setUpTestFiles() {
        configurePlugin(CakeThreeAndLaterPluginConfig(pluginName = "Blog", namespace = "\\Blog", pluginPath = "plugins/Blog"))
        myFixture.configureByFiles("cake4/src4/Controller/AppController.php")
    }

    private fun resolve(file: PsiFile, kind: ViewCallKind, name: String): ViewCallResolution? =
        viewCallResolution(Settings.getInstance(project), file.virtualFile, kind, name)

    private fun candidates(file: PsiFile, kind: ViewCallKind, name: String): List<String> =
        resolve(file, kind, name)!!.candidates.map { it.location.fullPath }

    private fun creates(file: PsiFile, kind: ViewCallKind, name: String): List<String> =
        resolve(file, kind, name)!!.createLocations.map { it.fullPath }

    private fun blogController(name: String = "Articles", action: String = "index") =
        controller(name, members = "public function $action() {}", namespace = "Blog\\Controller",
            directory = "cake4/plugins/Blog/src4/Controller")

    fun `test render in a template is under the template's directory and underscored`() {
        val file = template("Movie/index")
        assertEquals(listOf("cake4/templates/Movie/other_view.php"), candidates(file, ViewCallKind.RENDER, "otherView"))
    }

    fun `test render with a slash is not underscored`() {
        val file = template("Movie/index")
        assertEquals(listOf("cake4/templates/Movie/Sub/otherView.php"), candidates(file, ViewCallKind.RENDER, "Sub/otherView"))
    }

    fun `test render with a leading slash is from the templates root`() {
        val file = template("element/box")
        assertEquals(listOf("cake4/templates/Shared/other.php"), candidates(file, ViewCallKind.RENDER, "/Shared/other"))
    }

    fun `test render in a cell template is under the cell's directory`() {
        val file = template("cell/Widget/display")
        assertEquals(listOf("cake4/templates/cell/Widget/other.php"), candidates(file, ViewCallKind.RENDER, "other"))
    }

    fun `test an unslashed render in an element or layout names no file`() {
        assertNull(resolve(template("element/box"), ViewCallKind.RENDER, "other"))
        assertNull(resolve(template("layout/default"), ViewCallKind.RENDER, "other"))
    }

    fun `test element is under the element directory and not underscored`() {
        val file = template("Movie/index")
        assertEquals(listOf("cake4/templates/element/sideBar.php"), candidates(file, ViewCallKind.ELEMENT, "sideBar"))
    }

    fun `test an app template only app controllers render creates in the app`() {
        controller("Movie", members = "public function index() {}")
        val file = template("Movie/index")
        assertEquals(listOf("cake4/templates/element/box.php"), creates(file, ViewCallKind.ELEMENT, "box"))
    }

    fun `test a plugin template its own controller renders creates in the plugin or the app`() {
        blogController()
        val file = template("Articles/index", directory = blog)
        assertEquals(
            listOf("cake4/plugins/Blog/templates/element/box.php", "cake4/templates/element/box.php"),
            creates(file, ViewCallKind.ELEMENT, "box")
        )
    }

    fun `test a plugin template nothing renders creates in its plugin or the app`() {
        val file = template("Articles/index", directory = blog)
        assertEquals(
            listOf("cake4/plugins/Blog/templates/element/box.php", "cake4/templates/element/box.php"),
            creates(file, ViewCallKind.ELEMENT, "box")
        )
    }

    fun `test a plugin element only an app controller renders creates in the app`() {
        controller("Movie", members = "public function index() {}")
        template("Movie/index", "echo \$this->element('Blog.card');")
        val file = template("element/card", directory = blog)
        assertEquals(listOf("cake4/templates/element/box.php"), creates(file, ViewCallKind.ELEMENT, "box"))
    }

    fun `test an app template a plugin controller falls back to creates in that plugin too`() {
        blogController("Movie")
        val file = template("Movie/index")
        assertEquals(
            listOf("cake4/plugins/Blog/templates/element/box.php", "cake4/templates/element/box.php"),
            creates(file, ViewCallKind.ELEMENT, "box")
        )
    }

    fun `test a prefixed name creates in its plugin only`() {
        template("element/other", directory = blog)
        val file = template("Movie/index")
        assertEquals(listOf("cake4/plugins/Blog/templates/element/box.php"), creates(file, ViewCallKind.ELEMENT, "Blog.box"))
    }

    fun `test a prefixed render in a template is under the template's directory in the plugin`() {
        template("Movie/other", directory = blog)
        val file = template("Movie/index")
        assertEquals(
            listOf(
                "cake4/templates/plugin/Blog/Movie/other.php",
                "cake4/plugins/Blog/templates/Movie/other.php",
                "cake4/templates/Movie/other.php",
            ),
            candidates(file, ViewCallKind.RENDER, "Blog.other")
        )
    }

    fun `test an unknown plugin prefix is part of the element name`() {
        val file = template("Movie/index")
        assertEquals(listOf("cake4/templates/element/UnknownPlugin.sidebar.php"), candidates(file, ViewCallKind.ELEMENT, "UnknownPlugin.sidebar"))
    }

    fun `test an unknown plugin prefix is part of the template name and underscored with it`() {
        val file = template("Movie/index")
        assertEquals(listOf("cake4/templates/Movie/unknown_plugin.view_all.php"), candidates(file, ViewCallKind.RENDER, "UnknownPlugin.viewAll"))
    }

    fun `test a plugin with a directory and no setting is not a prefix`() {
        val file = template("Movie/index")
        template("element/box", directory = "cake4/plugins/Unconfigured/templates")
        assertEquals(listOf("cake4/templates/element/Unconfigured.box.php"), creates(file, ViewCallKind.ELEMENT, "Unconfigured.box"))
    }

    fun `test a prefix in another case than the configured plugin's is part of the name`() {
        val file = template("Movie/index")
        template("element/box", directory = blog)
        assertEquals(listOf("cake4/templates/element/blog.box.php"), creates(file, ViewCallKind.ELEMENT, "blog.box"))
    }

    fun `test a lower-case configured plugin is a prefix`() {
        configurePlugin(CakeThreeAndLaterPluginConfig(pluginName = "lower", namespace = "\\Lower", pluginPath = "plugins/lower"))
        template("element/other", directory = "cake4/plugins/lower/templates")
        val file = template("Movie/index")
        assertEquals(listOf("cake4/plugins/lower/templates/element/box.php"), creates(file, ViewCallKind.ELEMENT, "lower.box"))
    }

    fun `test a vendor-namespaced prefix names its configured plugin`() {
        configurePlugin(CakeThreeAndLaterPluginConfig(namespace = "\\Acme\\Vendored", pluginPath = "plugins/Vendored"))
        template("element/other", directory = "cake4/plugins/Vendored/templates")
        val file = template("Movie/index")
        assertEquals(listOf("cake4/plugins/Vendored/templates/element/box.php"), creates(file, ViewCallKind.ELEMENT, "Acme/Vendored.box"))
    }
}
