package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.core.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.view.ViewCallKind
import com.daveme.chocolateCakePHP.view.ViewCallResolution
import com.daveme.chocolateCakePHP.view.viewCallResolution
import com.intellij.psi.PsiFile

class ViewCallResolutionTest : Cake2BaseTestCase() {

    private val blog = "cake2/app/Plugin/Blog/View"

    override fun setUpTestFiles() {
        configurePlugin(CakeTwoPluginConfig(pluginName = "Blog", pluginPath = "app/Plugin/Blog"))
        myFixture.configureByFiles("cake2/app/Controller/AppController.php")
    }

    private fun resolve(file: PsiFile, kind: ViewCallKind, name: String): ViewCallResolution? =
        viewCallResolution(Settings.getInstance(project), file.virtualFile, kind, name)

    // The project's places, leaving out the framework's templates in the attached library:
    private fun candidates(file: PsiFile, kind: ViewCallKind, name: String): List<String> =
        allCandidates(file, kind, name).filter { it.startsWith("cake2/") }

    private fun allCandidates(file: PsiFile, kind: ViewCallKind, name: String): List<String> =
        resolve(file, kind, name)!!.candidates.map { it.location.fullPath }

    private fun creates(file: PsiFile, kind: ViewCallKind, name: String): List<String> =
        resolve(file, kind, name)!!.createLocations.map { it.fullPath }

    private fun blogController(name: String = "Articles", action: String = "index") =
        controller(name, members = "public function $action() {}", namespace = null,
            directory = "cake2/app/Plugin/Blog/Controller")

    fun `test render in a template is under the template's directory and underscored`() {
        val file = template("Movie/index")
        assertEquals(listOf("cake2/app/View/Movie/other_view.ctp"), candidates(file, ViewCallKind.RENDER, "otherView"))
    }

    fun `test render with a slash is not underscored`() {
        val file = template("Movie/index")
        assertEquals(listOf("cake2/app/View/Movie/Sub/otherView.ctp"), candidates(file, ViewCallKind.RENDER, "Sub/otherView"))
    }

    fun `test render with a leading slash is from the templates root`() {
        val file = template("Elements/box")
        assertEquals(listOf("cake2/app/View/Shared/other.ctp"), candidates(file, ViewCallKind.RENDER, "/Shared/other"))
    }

    fun `test an unslashed render in an element or layout names no file`() {
        assertNull(resolve(template("Elements/box"), ViewCallKind.RENDER, "other"))
        assertNull(resolve(template("Layouts/default"), ViewCallKind.RENDER, "other"))
    }

    fun `test the framework's templates are looked in last`() {
        val file = template("Movie/index")
        val candidates = allCandidates(file, ViewCallKind.ELEMENT, "sideBar")
        assertEquals("cake2/app/View/Elements/sideBar.ctp", candidates.first())
        assertTrue(candidates.last().endsWith("/lib/Cake/View/Elements/sideBar.ctp"))
        assertEquals(2, candidates.size)
    }

    fun `test element is under the element directory and not underscored`() {
        val file = template("Movie/index")
        assertEquals(listOf("cake2/app/View/Elements/sideBar.ctp"), candidates(file, ViewCallKind.ELEMENT, "sideBar"))
    }

    fun `test an app template only app controllers render creates in the app`() {
        controller("Movie", members = "public function index() {}")
        val file = template("Movie/index")
        assertEquals(listOf("cake2/app/View/Elements/box.ctp"), creates(file, ViewCallKind.ELEMENT, "box"))
    }

    fun `test a plugin template its own controller renders creates in the plugin or the app`() {
        blogController()
        val file = template("Articles/index", directory = blog)
        assertEquals(
            listOf("cake2/app/Plugin/Blog/View/Elements/box.ctp", "cake2/app/View/Elements/box.ctp"),
            creates(file, ViewCallKind.ELEMENT, "box")
        )
    }

    fun `test a plugin template nothing renders creates in its plugin or the app`() {
        val file = template("Articles/index", directory = blog)
        assertEquals(
            listOf("cake2/app/Plugin/Blog/View/Elements/box.ctp", "cake2/app/View/Elements/box.ctp"),
            creates(file, ViewCallKind.ELEMENT, "box")
        )
    }

    fun `test a plugin element only an app controller renders creates in the app`() {
        controller("Movie", members = "public function index() {}")
        template("Movie/index", "echo \$this->element('Blog.card');")
        val file = template("Elements/card", directory = blog)
        assertEquals(listOf("cake2/app/View/Elements/box.ctp"), creates(file, ViewCallKind.ELEMENT, "box"))
    }

    fun `test an app template a plugin controller falls back to creates in that plugin too`() {
        blogController("Movie")
        val file = template("Movie/index")
        assertEquals(
            listOf("cake2/app/Plugin/Blog/View/Elements/box.ctp", "cake2/app/View/Elements/box.ctp"),
            creates(file, ViewCallKind.ELEMENT, "box")
        )
    }

    fun `test a prefixed name creates in its plugin only`() {
        template("Elements/other", directory = blog)
        val file = template("Movie/index")
        assertEquals(listOf("cake2/app/Plugin/Blog/View/Elements/box.ctp"), creates(file, ViewCallKind.ELEMENT, "Blog.box"))
    }

    fun `test a prefixed render in a template is under the template's directory in the plugin`() {
        template("Movie/other", directory = blog)
        val file = template("Movie/index")
        assertEquals(
            listOf(
                "cake2/app/View/Plugin/Blog/Movie/other.ctp",
                "cake2/app/Plugin/Blog/View/Movie/other.ctp",
                "cake2/app/View/Movie/other.ctp",
            ),
            candidates(file, ViewCallKind.RENDER, "Blog.other")
        )
    }

    fun `test an unknown plugin prefix is part of the element name`() {
        val file = template("Movie/index")
        assertEquals(listOf("cake2/app/View/Elements/UnknownPlugin.sidebar.ctp"), candidates(file, ViewCallKind.ELEMENT, "UnknownPlugin.sidebar"))
    }

    fun `test an unknown plugin prefix is part of the template name and underscored with it`() {
        val file = template("Movie/index")
        assertEquals(listOf("cake2/app/View/Movie/unknown_plugin.view_all.ctp"), candidates(file, ViewCallKind.RENDER, "UnknownPlugin.viewAll"))
    }

    fun `test a plugin with a directory and no setting is not a prefix`() {
        val file = template("Movie/index")
        template("Elements/box", directory = "cake2/app/Plugin/Unconfigured/View")
        assertEquals(listOf("cake2/app/View/Elements/Unconfigured.box.ctp"), creates(file, ViewCallKind.ELEMENT, "Unconfigured.box"))
    }

    fun `test a prefix in another case than the configured plugin's is part of the name`() {
        val file = template("Movie/index")
        template("Elements/box", directory = blog)
        assertEquals(listOf("cake2/app/View/Elements/blog.box.ctp"), creates(file, ViewCallKind.ELEMENT, "blog.box"))
    }

    fun `test a lower-case configured plugin is a prefix`() {
        configurePlugin(CakeTwoPluginConfig(pluginName = "lower", pluginPath = "app/Plugin/lower"))
        template("Elements/other", directory = "cake2/app/Plugin/lower/View")
        val file = template("Movie/index")
        assertEquals(listOf("cake2/app/Plugin/lower/View/Elements/box.ctp"), creates(file, ViewCallKind.ELEMENT, "lower.box"))
    }
}
