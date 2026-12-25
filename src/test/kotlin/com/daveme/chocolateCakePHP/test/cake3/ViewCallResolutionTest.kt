package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.view.ViewCallKind
import com.daveme.chocolateCakePHP.view.ViewCallResolution
import com.daveme.chocolateCakePHP.view.viewCallResolution
import com.intellij.psi.PsiFile

class ViewCallResolutionTest : Cake3BaseTestCase() {

    private val blog = "cake3/plugins/Blog/src/Template"

    override fun setUpTestFiles() {
        configurePlugin(CakeThreeAndLaterPluginConfig(pluginName = "Blog", namespace = "\\Blog", pluginPath = "plugins/Blog"))
        myFixture.configureByFiles("cake3/src/Controller/AppController.php")
    }

    private fun resolve(file: PsiFile, kind: ViewCallKind, name: String): ViewCallResolution? =
        viewCallResolution(Settings.getInstance(project), file.virtualFile, kind, name)

    // The project's places, leaving out the framework's templates in the attached library:
    private fun candidates(file: PsiFile, kind: ViewCallKind, name: String): List<String> =
        allCandidates(file, kind, name).filter { it.startsWith("cake3/") }

    private fun allCandidates(file: PsiFile, kind: ViewCallKind, name: String): List<String> =
        resolve(file, kind, name)!!.candidates.map { it.location.fullPath }

    private fun creates(file: PsiFile, kind: ViewCallKind, name: String): List<String> =
        resolve(file, kind, name)!!.createLocations.map { it.fullPath }

    private fun blogController(name: String = "Articles", action: String = "index") =
        controller(name, members = "public function $action() {}", namespace = "Blog\\Controller",
            directory = "cake3/plugins/Blog/src/Controller")

    fun `test render in a template is under the template's directory and underscored`() {
        val file = template("Movie/index")
        assertEquals(listOf("cake3/src/Template/Movie/other_view.ctp"), candidates(file, ViewCallKind.RENDER, "otherView"))
    }

    fun `test render with a slash is not underscored`() {
        val file = template("Movie/index")
        assertEquals(listOf("cake3/src/Template/Movie/Sub/otherView.ctp"), candidates(file, ViewCallKind.RENDER, "Sub/otherView"))
    }

    fun `test render with a leading slash is from the templates root`() {
        val file = template("Element/box")
        assertEquals(listOf("cake3/src/Template/Shared/other.ctp"), candidates(file, ViewCallKind.RENDER, "/Shared/other"))
    }

    fun `test render in a cell template is under the cell's directory`() {
        val file = template("Cell/Widget/display")
        assertEquals(listOf("cake3/src/Template/Cell/Widget/other.ctp"), candidates(file, ViewCallKind.RENDER, "other"))
    }

    fun `test an unslashed render in an element or layout names no file`() {
        assertNull(resolve(template("Element/box"), ViewCallKind.RENDER, "other"))
        assertNull(resolve(template("Layout/default"), ViewCallKind.RENDER, "other"))
    }

    fun `test the framework's templates are looked in last`() {
        val file = template("Movie/index")
        val candidates = allCandidates(file, ViewCallKind.ELEMENT, "sideBar")
        assertEquals("cake3/src/Template/Element/sideBar.ctp", candidates.first())
        assertTrue(candidates.last().endsWith("/src/Template/Element/sideBar.ctp"))
        assertEquals(2, candidates.size)
    }

    fun `test element is under the element directory and not underscored`() {
        val file = template("Movie/index")
        assertEquals(listOf("cake3/src/Template/Element/sideBar.ctp"), candidates(file, ViewCallKind.ELEMENT, "sideBar"))
    }

    fun `test an app template only app controllers render creates in the app`() {
        controller("Movie", members = "public function index() {}")
        val file = template("Movie/index")
        assertEquals(listOf("cake3/src/Template/Element/box.ctp"), creates(file, ViewCallKind.ELEMENT, "box"))
    }

    fun `test a plugin template its own controller renders creates in the plugin or the app`() {
        blogController()
        val file = template("Articles/index", directory = blog)
        assertEquals(
            listOf("cake3/plugins/Blog/src/Template/Element/box.ctp", "cake3/src/Template/Element/box.ctp"),
            creates(file, ViewCallKind.ELEMENT, "box")
        )
    }

    fun `test a plugin template nothing renders creates in its plugin or the app`() {
        val file = template("Articles/index", directory = blog)
        assertEquals(
            listOf("cake3/plugins/Blog/src/Template/Element/box.ctp", "cake3/src/Template/Element/box.ctp"),
            creates(file, ViewCallKind.ELEMENT, "box")
        )
    }

    fun `test a plugin element only an app controller renders creates in the app`() {
        controller("Movie", members = "public function index() {}")
        template("Movie/index", "echo \$this->element('Blog.card');")
        val file = template("Element/card", directory = blog)
        assertEquals(listOf("cake3/src/Template/Element/box.ctp"), creates(file, ViewCallKind.ELEMENT, "box"))
    }

    fun `test an app template a plugin controller falls back to creates in that plugin too`() {
        blogController("Movie")
        val file = template("Movie/index")
        assertEquals(
            listOf("cake3/plugins/Blog/src/Template/Element/box.ctp", "cake3/src/Template/Element/box.ctp"),
            creates(file, ViewCallKind.ELEMENT, "box")
        )
    }

    fun `test a prefixed name creates in its plugin only`() {
        template("Element/other", directory = blog)
        val file = template("Movie/index")
        assertEquals(listOf("cake3/plugins/Blog/src/Template/Element/box.ctp"), creates(file, ViewCallKind.ELEMENT, "Blog.box"))
    }

    fun `test a prefixed render in a template is under the template's directory in the plugin`() {
        template("Movie/other", directory = blog)
        val file = template("Movie/index")
        assertEquals(
            listOf(
                "cake3/src/Template/Plugin/Blog/Movie/other.ctp",
                "cake3/plugins/Blog/src/Template/Movie/other.ctp",
                "cake3/src/Template/Movie/other.ctp",
            ),
            candidates(file, ViewCallKind.RENDER, "Blog.other")
        )
    }

    fun `test an unknown plugin prefix is part of the element name`() {
        val file = template("Movie/index")
        assertEquals(listOf("cake3/src/Template/Element/UnknownPlugin.sidebar.ctp"), candidates(file, ViewCallKind.ELEMENT, "UnknownPlugin.sidebar"))
    }

    fun `test an unknown plugin prefix is part of the template name and underscored with it`() {
        val file = template("Movie/index")
        assertEquals(listOf("cake3/src/Template/Movie/unknown_plugin.view_all.ctp"), candidates(file, ViewCallKind.RENDER, "UnknownPlugin.viewAll"))
    }

    fun `test a plugin with a directory and no setting is not a prefix`() {
        val file = template("Movie/index")
        template("Element/box", directory = "cake3/plugins/Unconfigured/src/Template")
        assertEquals(listOf("cake3/src/Template/Element/Unconfigured.box.ctp"), creates(file, ViewCallKind.ELEMENT, "Unconfigured.box"))
    }

    fun `test a prefix in another case than the configured plugin's is part of the name`() {
        val file = template("Movie/index")
        template("Element/box", directory = blog)
        assertEquals(listOf("cake3/src/Template/Element/blog.box.ctp"), creates(file, ViewCallKind.ELEMENT, "blog.box"))
    }

    fun `test a lower-case configured plugin is a prefix`() {
        configurePlugin(CakeThreeAndLaterPluginConfig(pluginName = "lower", namespace = "\\Lower", pluginPath = "plugins/lower"))
        template("Element/other", directory = "cake3/plugins/lower/src/Template")
        val file = template("Movie/index")
        assertEquals(listOf("cake3/plugins/lower/src/Template/Element/box.ctp"), creates(file, ViewCallKind.ELEMENT, "lower.box"))
    }

    fun `test a vendor-namespaced prefix names its configured plugin`() {
        configurePlugin(CakeThreeAndLaterPluginConfig(namespace = "\\Acme\\Vendored", pluginPath = "plugins/Vendored"))
        template("Element/other", directory = "cake3/plugins/Vendored/src/Template")
        val file = template("Movie/index")
        assertEquals(listOf("cake3/plugins/Vendored/src/Template/Element/box.ctp"), creates(file, ViewCallKind.ELEMENT, "Acme/Vendored.box"))
    }
}
