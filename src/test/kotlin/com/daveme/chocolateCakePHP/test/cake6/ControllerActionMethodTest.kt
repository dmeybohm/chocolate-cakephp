package com.daveme.chocolateCakePHP.test.cake6

import com.daveme.chocolateCakePHP.controller.ControllerMethodLineMarker
import com.daveme.chocolateCakePHP.test.ViewNavigation
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile

class ControllerActionMethodTest : Cake6BaseTestCase() {

    private val navigation by lazy { ViewNavigation(myFixture) }

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake6/src6/Controller/AppController.php")
    }

    private fun markers(element: PsiElement) =
        calculateLineMarkers(element, ControllerMethodLineMarker::class)

    private fun markedTemplates(element: PsiElement): Set<String> =
        gotoRelatedItems(markers(element).single())
            .mapNotNull { (it.element as? PsiFile)?.virtualFile?.path?.substringAfter("/cake6/templates/") }
            .toSet()

    fun `test a public framework hook has no default template`() {
        val controller = controller("Widgets", members = """
            public function beforeRender(\Cake\Event\EventInterface ${'$'}event) {<caret>}
            public function index() {}
        """.trimIndent())
        val hookTemplate = template("Widgets/before_render")
        template("Widgets/index")

        assertEmpty(navigation.related(hookTemplate))
        assertEmpty(markers(methodName(controller, "beforeRender")))
        assertEquals(setOf("Widgets/index.php"), markedTemplates(methodName(controller, "index")))
        assertEmpty(navigation.toggledTemplates(controller, "/$templatesDirectory/"))
    }

    fun `test a hook that sets a template path has no default template under it`() {
        val controller = controller("Widgets", members = """
            public function beforeFilter(\Cake\Event\EventInterface ${'$'}event) {
                ${'$'}this->viewBuilder()->setTemplatePath('Gadgets');<caret>
            }
        """.trimIndent())
        val underPath = template("Gadgets/before_filter")
        val unmoved = template("Widgets/before_filter")

        assertEmpty(navigation.related(underPath))
        assertEmpty(navigation.related(unmoved))
        assertEmpty(markers(methodName(controller, "beforeFilter")))
        assertEmpty(navigation.toggledTemplates(controller, "/$templatesDirectory/"))
    }

    fun `test a template rendered in a hook is still found`() {
        val controller = controller("Widgets", members = """
            public function beforeFilter(\Cake\Event\EventInterface ${'$'}event) {
                ${'$'}this->render('early');<caret>
            }
        """.trimIndent())
        val early = template("Widgets/early")
        template("Widgets/before_filter")

        assertEquals(setOf("Controllers: WidgetsController::beforeFilter()"), navigation.related(early))
        assertEquals(setOf("Widgets/early.php"), markedTemplates(methodName(controller, "beforeFilter")))
        assertEquals(listOf("Widgets/early.php"), navigation.toggledTemplates(controller, "/$templatesDirectory/"))
    }

    fun `test a template set in a hook under a template path is found under it`() {
        val controller = controller("Widgets", members = """
            public function beforeRender(\Cake\Event\EventInterface ${'$'}event) {
                ${'$'}this->viewBuilder()->setTemplatePath('Gadgets');
                ${'$'}this->viewBuilder()->setTemplate('swappedView');
            }
        """.trimIndent())
        template("Gadgets/swapped_view")
        template("Gadgets/before_render")

        assertEquals(
            setOf("Gadgets/swapped_view.php"),
            markedTemplates(methodName(controller, "beforeRender"))
        )
    }

    fun `test a public override of a protected Controller method is a hook`() {
        val controller = controller("Widgets", members = """
            public function chooseViewClass(): ?string { return null; }
        """.trimIndent())
        val hookTemplate = template("Widgets/choose_view_class")

        assertEmpty(navigation.related(hookTemplate))
        assertEmpty(markers(methodName(controller, "chooseViewClass")))
    }

    fun `test a public override of the protected templatePath method is a hook`() {
        val controller = controller("Widgets", members = """
            public function templatePath(): string { return parent::templatePath(); }
        """.trimIndent())
        val hookTemplate = template("Widgets/template_path")

        assertEmpty(navigation.related(hookTemplate))
        assertEmpty(markers(methodName(controller, "templatePath")))
    }

    fun `test a public method named like a Controller trait method is a hook`() {
        val controller = controller("Widgets", members = """
            public function viewBuilder(): \Cake\View\ViewBuilder { return parent::viewBuilder(); }
        """.trimIndent())
        val hookTemplate = template("Widgets/view_builder")

        assertEmpty(navigation.related(hookTemplate))
        assertEmpty(markers(methodName(controller, "viewBuilder")))
    }

    fun `test an underscore-prefixed public method is an action`() {
        val controller = controller("Widgets", members = """
            public function _hidden() {}
        """.trimIndent())
        val actionTemplate = template("Widgets/_hidden")

        assertEquals(setOf("Controllers: WidgetsController::_hidden()"), navigation.related(actionTemplate))
        assertEquals(setOf("Widgets/_hidden.php"), markedTemplates(methodName(controller, "_hidden")))
    }

}
