package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.view.ViewCallResolution
import com.daveme.chocolateCakePHP.view.viewCallResolution
import com.intellij.psi.PsiFile

class ViewCallResolutionTest : Cake5BaseTestCase() {

    private val blog = "cake5/plugins/Blog/templates"

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake5/src5/Controller/AppController.php")
    }

    private fun resolve(file: PsiFile, method: String, name: String): ViewCallResolution? =
        viewCallResolution(project, Settings.getInstance(project), file.virtualFile, method, name)

    private fun candidates(file: PsiFile, method: String, name: String): List<String> =
        resolve(file, method, name)!!.candidates.map { it.viewPath.fullPath }

    private fun creates(file: PsiFile, method: String, name: String): List<String> =
        resolve(file, method, name)!!.createPaths.map { it.fullPath }

    private fun blogController(name: String = "Articles", action: String = "index") =
        controller(name, members = "public function $action() {}", namespace = "Blog\\Controller",
            directory = "cake5/plugins/Blog/src5/Controller")

    fun `test render in a template is under the template's directory and underscored`() {
        val file = template("Movie/index")
        assertEquals(listOf("cake5/templates/Movie/other_view.php"), candidates(file, "render", "otherView"))
    }

    fun `test render with a slash is not underscored`() {
        val file = template("Movie/index")
        assertEquals(listOf("cake5/templates/Movie/Sub/otherView.php"), candidates(file, "render", "Sub/otherView"))
    }

    fun `test render with a leading slash is from the templates root`() {
        val file = template("element/box")
        assertEquals(listOf("cake5/templates/Shared/other.php"), candidates(file, "render", "/Shared/other"))
    }

    fun `test render in a cell template is under the cell's directory`() {
        val file = template("cell/Widget/display")
        assertEquals(listOf("cake5/templates/cell/Widget/other.php"), candidates(file, "render", "other"))
    }

    fun `test an unslashed render in an element or layout names no file`() {
        assertNull(resolve(template("element/box"), "render", "other"))
        assertNull(resolve(template("layout/default"), "render", "other"))
    }

    fun `test element is under the element directory and not underscored`() {
        val file = template("Movie/index")
        assertEquals(listOf("cake5/templates/element/sideBar.php"), candidates(file, "element", "sideBar"))
    }

    fun `test an app template only app controllers render creates in the app`() {
        controller("Movie", members = "public function index() {}")
        val file = template("Movie/index")
        assertEquals(listOf("cake5/templates/element/box.php"), creates(file, "element", "box"))
    }

    fun `test a plugin template its own controller renders creates in the plugin or the app`() {
        blogController()
        val file = template("Articles/index", directory = blog)
        assertEquals(
            listOf("cake5/plugins/Blog/templates/element/box.php", "cake5/templates/element/box.php"),
            creates(file, "element", "box")
        )
    }

    fun `test a plugin template nothing renders creates in its plugin or the app`() {
        val file = template("Articles/index", directory = blog)
        assertEquals(
            listOf("cake5/plugins/Blog/templates/element/box.php", "cake5/templates/element/box.php"),
            creates(file, "element", "box")
        )
    }

    fun `test a plugin element only an app controller renders creates in the app`() {
        controller("Movie", members = "public function index() {}")
        template("Movie/index", "echo \$this->element('Blog.card');")
        val file = template("element/card", directory = blog)
        assertEquals(listOf("cake5/templates/element/box.php"), creates(file, "element", "box"))
    }

    fun `test an app template a plugin controller falls back to creates in that plugin too`() {
        blogController("Movie")
        val file = template("Movie/index")
        assertEquals(
            listOf("cake5/plugins/Blog/templates/element/box.php", "cake5/templates/element/box.php"),
            creates(file, "element", "box")
        )
    }

    fun `test a prefixed name creates in its plugin only`() {
        template("element/other", directory = blog)
        val file = template("Movie/index")
        assertEquals(listOf("cake5/plugins/Blog/templates/element/box.php"), creates(file, "element", "Blog.box"))
    }

    fun `test a prefixed render in a template is under the template's directory in the plugin`() {
        template("Movie/other", directory = blog)
        val file = template("Movie/index")
        assertEquals(
            listOf(
                "cake5/templates/plugin/Blog/Movie/other.php",
                "cake5/plugins/Blog/templates/Movie/other.php",
                "cake5/templates/Movie/other.php",
            ),
            candidates(file, "render", "Blog.other")
        )
    }

    fun `test an unknown plugin prefix names no file`() {
        val file = template("Movie/index")
        assertNull(resolve(file, "element", "UnknownPlugin.sidebar"))
    }

    fun `test a conventional plugin no configuration names is known`() {
        val file = template("Movie/index")
        template("element/other", directory = blog)
        assertEquals(listOf("cake5/plugins/Blog/templates/element/box.php"), creates(file, "element", "Blog.box"))
    }
}
