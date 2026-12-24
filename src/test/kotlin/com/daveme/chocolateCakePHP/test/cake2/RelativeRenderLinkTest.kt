package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.test.ViewNavigation
import com.daveme.chocolateCakePHP.view.template.RenderingControllers
import com.daveme.chocolateCakePHP.view.template.viewFileOf
import com.intellij.psi.PsiFile

class RelativeRenderLinkTest : Cake2BaseTestCase() {

    private val navigation by lazy { ViewNavigation(myFixture) }
    private val nesting = "\\NestingController"
    private val shared = "\\SharedController"

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake2/app/Controller/AppController.php")
    }

    private fun controllers(file: PsiFile): List<String> {
        val settings = Settings.getInstance(project)
        return RenderingControllers.of(project, viewFileOf(project, settings, file.virtualFile)!!)
    }

    fun `test a relative render from outside the controller directory does not link the decoy`() {
        controller("Nesting", members = "public function index() { \$this->render('/Shared/outer'); }")
        template("Shared/outer", "echo \$this->render('other');")
        val decoy = template("Shared/other")

        assertEquals(emptyList<String>(), controllers(decoy))
    }

    fun `test the decoy does not list the calling file when only another controller renders it`() {
        controller("Nesting", members = "public function index() { \$this->render('/Shared/outer'); }")
        template("Shared/outer", "echo \$this->render('other');")
        val decoy = template("Shared/other")

        assertEquals(emptySet<String>(), navigation.related(decoy))
        assertNull(navigation.toggle(decoy).openedFile)
    }

    fun `test the calling file is listed when nothing renders it`() {
        template("Shared/outer", "echo \$this->render('other');")
        val other = template("Shared/other")

        assertEquals(setOf("Views: outer.ctp"), navigation.related(other))
        assertEquals("outer.ctp", navigation.toggle(other).openedFile)
    }

    fun `test a relative render from the controller directory keeps its controller`() {
        controller("Shared", members = "public function index() {}")
        template("Shared/index", "echo \$this->render('other');")
        val other = template("Shared/other")

        assertEquals(listOf(shared), controllers(other))
        assertEquals(setOf("Views: index.ctp"), navigation.related(other))
    }

    fun `test a leading slash render is not directory relative`() {
        controller("Nesting", members = "public function index() { \$this->render('/Shared/outer'); }")
        template("Shared/outer", "echo \$this->render('/Shared/other');")
        val other = template("Shared/other")

        assertEquals(listOf(nesting), controllers(other))
    }

    fun `test an element is not directory relative`() {
        controller("Nesting", members = "public function index() { \$this->render('/Shared/outer'); }")
        template("Shared/outer", "echo \$this->element('box');")
        val box = template("Elements/box")

        assertEquals(listOf(nesting), controllers(box))
    }

    fun `test a ternary with a leading slash branch reaching the file is not directory relative`() {
        controller("Nesting", members = "public function index() { \$this->render('/Shared/outer'); }")
        template("Shared/outer", "echo \$this->render(\$a ? '/Shared/other' : 'other');")
        val other = template("Shared/other")

        assertEquals(listOf(nesting), controllers(other))
    }

    fun `test a viewPath assignment in the action carries no relative hop`() {
        controller("Shared", members = """
            public function index() {
                ${'$'}this->viewPath = 'Nesting';
                ${'$'}this->render('/Shared/index');
            }
        """.trimIndent())
        template("Shared/index", "echo \$this->render('other');")
        val other = template("Shared/other")

        assertEquals(emptyList<String>(), controllers(other))
        assertEquals(emptySet<String>(), navigation.related(other))
    }

    fun `test a viewPath assignment in beforeFilter carries no relative hop`() {
        controller("Shared", members = """
            public function beforeFilter() { ${'$'}this->viewPath = 'Nesting'; }
            public function index() {}
        """.trimIndent())
        template("Shared/index", "echo \$this->render('other');")
        val other = template("Shared/other")

        assertEquals(emptyList<String>(), controllers(other))
    }

    fun `test a declared viewPath carries no relative hop`() {
        controller("Shared", members = """
            public ${'$'}viewPath = 'Nesting';
            public function index() {}
        """.trimIndent())
        template("Shared/index", "echo \$this->render('other');")
        val other = template("Shared/other")

        assertEquals(emptyList<String>(), controllers(other))
    }

    fun `test a relative render in an element carries no controller`() {
        controller("Shared", members = "public function index() {}")
        template("Shared/index", "echo \$this->element('box');")
        template("Elements/box", "echo \$this->render('other');")
        val other = template("Elements/other")

        assertEquals(emptyList<String>(), controllers(other))
    }

    fun `test the template actually reached learns the calling file`() {
        controller("Nesting", members = "public function index() { \$this->render('/Shared/outer'); }")
        template("Shared/outer", "echo \$this->render('other');")
        val reached = template("Nesting/other")

        assertEquals(listOf(nesting), controllers(reached))
        assertEquals(setOf("Views: outer.ctp"), navigation.related(reached))
    }
}
