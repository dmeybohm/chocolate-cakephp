package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.controller.ControllerMethodLineMarker
import com.daveme.chocolateCakePHP.test.ViewNavigation
import com.daveme.chocolateCakePHP.view.TemplateGotoDeclarationHandler
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.MethodReference

class ViewBuilderTemplatePathTest : Cake5BaseTestCase() {

    private val navigation by lazy { ViewNavigation(myFixture) }

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake5/src5/Controller/AppController.php")
    }

    private fun markedTemplates(element: PsiElement): Set<String> {
        val marker = calculateLineMarkers(element, ControllerMethodLineMarker::class).single()
        return gotoRelatedItems(marker)
            .mapNotNull { (it.element as? PsiFile)?.virtualFile?.path?.substringAfter("/cake5/templates/") }
            .toSet()
    }

    private fun methodName(file: PsiFile, name: String): PsiElement =
        PsiTreeUtil.findChildrenOfType(file, Method::class.java).single { it.name == name }.nameIdentifier!!

    // The leaf of the `$this` that the call to [name] in [file] starts with
    private fun thisOfCall(file: PsiFile, name: String): PsiElement {
        var receiver: PsiElement? = PsiTreeUtil.findChildrenOfType(file, MethodReference::class.java)
            .first { it.name == name }
        while (receiver is MethodReference) {
            receiver = receiver.classReference
        }
        return receiver!!.firstChild
    }

    private fun declarations(file: PsiFile, literal: String): Set<String> {
        myFixture.configureFromExistingVirtualFile(file.virtualFile)
        myFixture.editor.caretModel.moveToOffset(myFixture.file.text.indexOf("'$literal'") + 1)
        return gotoDeclarationHandlerTargets(TemplateGotoDeclarationHandler()).orEmpty()
            .mapNotNull { (it as? PsiFile)?.virtualFile?.path?.substringAfter("/cake5/templates/") }
            .toSet()
    }

    fun `test setTemplatePath alone moves the action's default template`() {
        val controller = controller(
            "Widgets",
            members = "public function viewAll() { \$this->viewBuilder()->setTemplatePath('Gadgets'); }"
        )
        val moved = template("Gadgets/view_all")
        template("Widgets/view_all")

        assertEquals(setOf("Controllers: WidgetsController::viewAll()"), navigation.related(moved))
        assertEquals(
            setOf("Gadgets/view_all.php", "Widgets/view_all.php"),
            markedTemplates(methodName(controller, "viewAll"))
        )
    }

    fun `test setTemplatePath after setTemplate applies to it`() {
        val controller = controller("Widgets", members = """
            public function index() {
                ${'$'}this->viewBuilder()->setTemplate('viewAll');
                ${'$'}this->viewBuilder()->setTemplatePath('Gadgets');
            }
        """.trimIndent())
        val moved = template("Gadgets/view_all")
        val unmoved = template("Widgets/view_all")

        assertEquals(setOf("Controllers: WidgetsController::index()"), navigation.related(moved))
        assertEmpty(navigation.related(unmoved))
        assertEquals(setOf("Gadgets/view_all.php"), markedTemplates(methodName(controller, "index")))
        assertEquals(setOf("Gadgets/view_all.php"), markedTemplates(thisOfCall(controller, "setTemplate")))
        assertEquals(setOf("Gadgets/view_all.php"), declarations(controller, "viewAll"))
    }

    fun `test setTemplatePath applies to a render call`() {
        val controller = controller("Widgets", members = """
            public function index() {
                ${'$'}this->viewBuilder()->setTemplatePath('Gadgets');
                ${'$'}this->render('viewAll');
            }
        """.trimIndent())
        val moved = template("Gadgets/view_all")
        val unmoved = template("Widgets/view_all")

        assertEquals(setOf("Controllers: WidgetsController::index()"), navigation.related(moved))
        assertEmpty(navigation.related(unmoved))
        assertEquals(setOf("Gadgets/view_all.php"), markedTemplates(methodName(controller, "index")))
        assertEquals(setOf("Gadgets/view_all.php"), markedTemplates(thisOfCall(controller, "render")))
        assertEquals(setOf("Gadgets/view_all.php"), declarations(controller, "viewAll"))
    }

    fun `test setTemplatePath leaves a render name with a slash alone`() {
        val controller = controller("Widgets", members = """
            public function index() {
                ${'$'}this->viewBuilder()->setTemplatePath('Gadgets');
                ${'$'}this->render('Sub/view_all');
            }
        """.trimIndent())
        val nested = template("Widgets/Sub/view_all")

        assertEquals(setOf("Controllers: WidgetsController::index()"), navigation.related(nested))
        assertEquals(setOf("Widgets/Sub/view_all.php"), declarations(controller, "Sub/view_all"))
    }

    fun `test every setTemplatePath in an action is combined with every template`() {
        val controller = controller("Widgets", members = """
            public function index() {
                if (${'$'}this->request->is('ajax')) {
                    ${'$'}this->viewBuilder()->setTemplatePath('Gadgets');
                } else {
                    ${'$'}this->viewBuilder()->setTemplatePath('Gizmos');
                }
                ${'$'}this->viewBuilder()->setTemplate('viewAll');
            }
        """.trimIndent())
        val first = template("Gadgets/view_all")
        val second = template("Gizmos/view_all")

        assertEquals(setOf("Controllers: WidgetsController::index()"), navigation.related(first))
        assertEquals(setOf("Controllers: WidgetsController::index()"), navigation.related(second))
        assertEquals(
            setOf("Gadgets/view_all.php", "Gizmos/view_all.php"),
            markedTemplates(methodName(controller, "index"))
        )
    }

    fun `test setTemplatePath in another action does not apply`() {
        controller("Widgets", members = """
            public function index() {
                ${'$'}this->viewBuilder()->setTemplate('viewAll');
            }
            public function other() {
                ${'$'}this->viewBuilder()->setTemplatePath('Gadgets');
            }
        """.trimIndent())
        val moved = template("Gadgets/view_all")
        val unmoved = template("Widgets/view_all")

        assertEmpty(navigation.related(moved))
        assertEquals(setOf("Controllers: WidgetsController::index()"), navigation.related(unmoved))
    }
}
