package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.view.ViewCallResolution
import com.daveme.chocolateCakePHP.view.viewCallResolution
import com.intellij.psi.PsiFile

class ViewCallResolutionTest : Cake2BaseTestCase() {

    private val blog = "cake2/app/Plugin/Blog/View"

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake2/app/Controller/AppController.php")
    }

    private fun resolve(file: PsiFile, method: String, name: String): ViewCallResolution? =
        viewCallResolution(project, Settings.getInstance(project), file.virtualFile, method, name)

    private fun candidates(file: PsiFile, method: String, name: String): List<String> =
        resolve(file, method, name)!!.candidates.map { it.viewPath.fullPath }

    private fun creates(file: PsiFile, method: String, name: String): List<String> =
        resolve(file, method, name)!!.createPaths.map { it.fullPath }

    private fun blogController(name: String = "Articles", action: String = "index") =
        controller(name, members = "public function $action() {}", namespace = null,
            directory = "cake2/app/Plugin/Blog/Controller")

    fun `test render in a template is under the template's directory and underscored`() {
        val file = template("Movie/index")
        assertEquals(listOf("cake2/app/View/Movie/other_view.ctp"), candidates(file, "render", "otherView"))
    }

    fun `test render with a slash is not underscored`() {
        val file = template("Movie/index")
        assertEquals(listOf("cake2/app/View/Movie/Sub/otherView.ctp"), candidates(file, "render", "Sub/otherView"))
    }

    fun `test render with a leading slash is from the templates root`() {
        val file = template("Elements/box")
        assertEquals(listOf("cake2/app/View/Shared/other.ctp"), candidates(file, "render", "/Shared/other"))
    }


    fun `test an unslashed render in an element or layout names no file`() {
        assertNull(resolve(template("Elements/box"), "render", "other"))
        assertNull(resolve(template("Layouts/default"), "render", "other"))
    }

    fun `test element is under the element directory and not underscored`() {
        val file = template("Movie/index")
        assertEquals(listOf("cake2/app/View/Elements/sideBar.ctp"), candidates(file, "element", "sideBar"))
    }

    fun `test an app template only app controllers render creates in the app`() {
        controller("Movie", members = "public function index() {}")
        val file = template("Movie/index")
        assertEquals(listOf("cake2/app/View/Elements/box.ctp"), creates(file, "element", "box"))
    }

    fun `test a plugin template its own controller renders creates in the plugin or the app`() {
        blogController()
        val file = template("Articles/index", directory = blog)
        assertEquals(
            listOf("cake2/app/Plugin/Blog/View/Elements/box.ctp", "cake2/app/View/Elements/box.ctp"),
            creates(file, "element", "box")
        )
    }

    fun `test a plugin template nothing renders creates in its plugin or the app`() {
        val file = template("Articles/index", directory = blog)
        assertEquals(
            listOf("cake2/app/Plugin/Blog/View/Elements/box.ctp", "cake2/app/View/Elements/box.ctp"),
            creates(file, "element", "box")
        )
    }

    fun `test a plugin element only an app controller renders creates in the app`() {
        controller("Movie", members = "public function index() {}")
        template("Movie/index", "echo \$this->element('Blog.card');")
        val file = template("Elements/card", directory = blog)
        assertEquals(listOf("cake2/app/View/Elements/box.ctp"), creates(file, "element", "box"))
    }

    fun `test an app template a plugin controller falls back to creates in that plugin too`() {
        blogController("Movie")
        val file = template("Movie/index")
        assertEquals(
            listOf("cake2/app/Plugin/Blog/View/Elements/box.ctp", "cake2/app/View/Elements/box.ctp"),
            creates(file, "element", "box")
        )
    }

    fun `test a prefixed name creates in its plugin only`() {
        template("Elements/other", directory = blog)
        val file = template("Movie/index")
        assertEquals(listOf("cake2/app/Plugin/Blog/View/Elements/box.ctp"), creates(file, "element", "Blog.box"))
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
            candidates(file, "render", "Blog.other")
        )
    }
}
