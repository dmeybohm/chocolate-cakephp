package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.controller.ControllerMethodLineMarker
import com.daveme.chocolateCakePHP.test.ViewNavigation
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile

class ControllerActionMethodTest : Cake2BaseTestCase() {

    private val navigation by lazy { ViewNavigation(myFixture) }

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake2/app/Controller/AppController.php")
    }

    private fun markers(element: PsiElement) =
        calculateLineMarkers(element, ControllerMethodLineMarker::class)

    private fun markedTemplates(element: PsiElement): Set<String> =
        gotoRelatedItems(markers(element).single())
            .mapNotNull { (it.element as? PsiFile)?.virtualFile?.path?.substringAfter("/cake2/app/View/") }
            .toSet()

    fun `test a public framework hook has no default template`() {
        val controller = controller("Widgets", members = """
            public function beforeRender() {<caret>}
            public function index() {}
        """.trimIndent())
        val hookTemplate = template("Widgets/before_render")
        template("Widgets/index")

        assertEmpty(navigation.related(hookTemplate))
        assertEmpty(markers(methodName(controller, "beforeRender")))
        assertEquals(setOf("Widgets/index.ctp"), markedTemplates(methodName(controller, "index")))
        assertEmpty(navigation.toggledTemplates(controller, "/$templatesDirectory/"))
    }

    fun `test a template rendered in a hook is still found`() {
        val controller = controller("Widgets", members = """
            public function beforeFilter() {
                ${'$'}this->render('early');<caret>
            }
        """.trimIndent())
        val early = template("Widgets/early")
        template("Widgets/before_filter")

        assertEquals(setOf("Controllers: WidgetsController::beforeFilter()"), navigation.related(early))
        assertEquals(setOf("Widgets/early.ctp"), markedTemplates(methodName(controller, "beforeFilter")))
        assertEquals(listOf("Widgets/early.ctp"), navigation.toggledTemplates(controller, "/$templatesDirectory/"))
    }

    fun `test a view assigned in a hook is still found`() {
        val controller = controller("Widgets", members = """
            public function beforeRender() {
                ${'$'}this->view = 'swappedView';
            }
        """.trimIndent())
        template("Widgets/swapped_view")
        template("Widgets/before_render")

        assertEquals(setOf("Widgets/swapped_view.ctp"), markedTemplates(methodName(controller, "beforeRender")))
    }

    fun `test a public method named like a CakePHP 2 only Controller method is a hook`() {
        val controller = controller("Widgets", members = """
            public function flash(${'$'}message, ${'$'}url) {}
        """.trimIndent())
        val hookTemplate = template("Widgets/flash")

        assertEmpty(navigation.related(hookTemplate))
        assertEmpty(markers(methodName(controller, "flash")))
    }

    fun `test an underscore-prefixed public method is not an action`() {
        val controller = controller("Widgets", members = """
            public function _hidden() {}
        """.trimIndent())
        val hookTemplate = template("Widgets/_hidden")

        assertEmpty(navigation.related(hookTemplate))
        assertEmpty(markers(methodName(controller, "_hidden")))
    }

    fun `test an admin-prefixed public method is an action`() {
        val controller = controller("Widgets", members = """
            public function admin_index() {}
        """.trimIndent())
        val actionTemplate = template("Widgets/admin_index")

        assertEquals(setOf("Controllers: WidgetsController::admin_index()"), navigation.related(actionTemplate))
        assertEquals(setOf("Widgets/admin_index.ctp"), markedTemplates(methodName(controller, "admin_index")))
    }

}
