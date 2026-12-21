package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.MethodTemplateNames
import com.daveme.chocolateCakePHP.cake.actionNamesFromControllerMethod
import com.daveme.chocolateCakePHP.cake.actionNamesFromViewBuilderCall
import com.daveme.chocolateCakePHP.controller.ControllerMethodLineMarker
import com.daveme.chocolateCakePHP.test.ViewNavigation
import com.daveme.chocolateCakePHP.view.ClassTemplateLookup
import com.daveme.chocolateCakePHP.view.TemplateGotoDeclarationHandler
import com.daveme.chocolateCakePHP.view.templateKeysOf
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.MethodReference

class ViewBuilderTemplatePathTest : Cake3BaseTestCase() {

    private val navigation by lazy { ViewNavigation(myFixture) }

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake3/src/Controller/AppController.php")
    }

    private fun markedTemplates(element: PsiElement): Set<String> {
        val marker = calculateLineMarkers(element, ControllerMethodLineMarker::class).single()
        return gotoRelatedItems(marker)
            .mapNotNull { (it.element as? PsiFile)?.virtualFile?.path?.substringAfter("/cake3/src/Template/") }
            .toSet()
    }

    // The leaf of the `$this` that the call to [name] in [file] starts with, or of the one whose
    // argument is [literal]
    private fun thisOfCall(file: PsiFile, name: String, literal: String? = null): PsiElement {
        var receiver: PsiElement? = PsiTreeUtil.findChildrenOfType(file, MethodReference::class.java)
            .first { it.name == name && (literal == null || it.parameterList?.text == "'$literal'") }
        while (receiver is MethodReference) {
            receiver = receiver.classReference
        }
        return receiver!!.firstChild
    }

    private fun declarations(file: PsiFile, literal: String): Set<String> {
        configure(file)
        myFixture.editor.caretModel.moveToOffset(myFixture.file.text.indexOf("'$literal'") + 1)
        return gotoDeclarationHandlerTargets(TemplateGotoDeclarationHandler()).orEmpty()
            .mapNotNull { (it as? PsiFile)?.virtualFile?.path?.substringAfter("/cake3/src/Template/") }
            .toSet()
    }

    private fun pluginDeclarations(file: PsiFile, literal: String): Set<String> {
        configure(file)
        myFixture.editor.caretModel.moveToOffset(myFixture.file.text.indexOf("'$literal'") + 1)
        return gotoDeclarationHandlerTargets(TemplateGotoDeclarationHandler()).orEmpty()
            .mapNotNull { (it as? PsiFile)?.virtualFile?.path?.substringAfter("/cake3/") }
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
            setOf("Gadgets/view_all.ctp", "Widgets/view_all.ctp"),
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
        assertEquals(setOf("Controllers: WidgetsController::index()"), navigation.related(unmoved))
        assertEquals(
            setOf("Gadgets/view_all.ctp", "Widgets/view_all.ctp"),
            markedTemplates(methodName(controller, "index"))
        )
        assertEquals(
            setOf("Gadgets/view_all.ctp", "Widgets/view_all.ctp"),
            markedTemplates(thisOfCall(controller, "setTemplate"))
        )
        assertEquals(
            setOf("Gadgets/view_all.ctp", "Widgets/view_all.ctp"),
            declarations(controller, "viewAll")
        )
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
        assertEquals(setOf("Controllers: WidgetsController::index()"), navigation.related(unmoved))
        assertEquals(
            setOf("Gadgets/view_all.ctp", "Widgets/view_all.ctp"),
            markedTemplates(methodName(controller, "index"))
        )
        assertEquals(
            setOf("Gadgets/view_all.ctp", "Widgets/view_all.ctp"),
            markedTemplates(thisOfCall(controller, "render"))
        )
        assertEquals(
            setOf("Gadgets/view_all.ctp", "Widgets/view_all.ctp"),
            declarations(controller, "viewAll")
        )
    }

    fun `test setTemplatePath after a render call does not apply to it`() {
        val controller = controller("Widgets", members = """
            public function index() {
                ${'$'}this->render('viewAll');
                ${'$'}this->viewBuilder()->setTemplatePath('Gadgets');
            }
        """.trimIndent())
        val moved = template("Gadgets/view_all")
        val unmoved = template("Widgets/view_all")

        assertEmpty(navigation.related(moved))
        assertEquals(setOf("Controllers: WidgetsController::index()"), navigation.related(unmoved))
        assertEquals(setOf("Widgets/view_all.ctp"), markedTemplates(methodName(controller, "index")))
        assertEquals(setOf("Widgets/view_all.ctp"), markedTemplates(thisOfCall(controller, "render")))
        assertEquals(setOf("Widgets/view_all.ctp"), declarations(controller, "viewAll"))
    }

    fun `test setTemplatePath applies to a render name with a slash`() {
        val controller = controller("Widgets", members = """
            public function index() {
                ${'$'}this->viewBuilder()->setTemplatePath('Gadgets');
                ${'$'}this->render('Sub/view_all');
            }
        """.trimIndent())
        val moved = template("Gadgets/Sub/view_all")
        val unmoved = template("Widgets/Sub/view_all")

        assertEquals(setOf("Controllers: WidgetsController::index()"), navigation.related(moved))
        assertEquals(setOf("Controllers: WidgetsController::index()"), navigation.related(unmoved))
        assertEquals(
            setOf("Gadgets/Sub/view_all.ctp", "Widgets/Sub/view_all.ctp"),
            markedTemplates(thisOfCall(controller, "render"))
        )
        assertEquals(
            setOf("Gadgets/Sub/view_all.ctp", "Widgets/Sub/view_all.ctp"),
            declarations(controller, "Sub/view_all")
        )
    }

    fun `test setTemplatePath applies to a render name with a dot that is not a plugin prefix`() {
        val controller = controller("Widgets", members = """
            public function index() {
                ${'$'}this->viewBuilder()->setTemplatePath('Gadgets');
                ${'$'}this->render('page.mobile');
            }
        """.trimIndent())
        val moved = template("Gadgets/page.mobile")
        val unmoved = template("Widgets/page.mobile")

        assertEquals(setOf("Controllers: WidgetsController::index()"), navigation.related(moved))
        assertEquals(setOf("Controllers: WidgetsController::index()"), navigation.related(unmoved))
        assertEquals(
            setOf("Gadgets/page.mobile.ctp", "Widgets/page.mobile.ctp"),
            markedTemplates(thisOfCall(controller, "render"))
        )
        assertEquals(
            setOf("Gadgets/page.mobile.ctp", "Widgets/page.mobile.ctp"),
            declarations(controller, "page.mobile")
        )
    }

    fun `test a setTemplate name with a slash and no path is under the controller's directory`() {
        val controller = controller("Widgets", members = """
            public function index() {
                ${'$'}this->viewBuilder()->setTemplate('Sub/view_all');
            }
        """.trimIndent())
        val nested = template("Widgets/Sub/view_all")
        val fromRoot = template("Sub/view_all")

        assertEquals(setOf("Controllers: WidgetsController::index()"), navigation.related(nested))
        assertEmpty(navigation.related(fromRoot))
        assertEquals(setOf("Widgets/Sub/view_all.ctp"), markedTemplates(methodName(controller, "index")))
        assertEquals(
            setOf("Widgets/Sub/view_all.ctp"),
            markedTemplates(thisOfCall(controller, "setTemplate"))
        )
        assertEquals(setOf("Widgets/Sub/view_all.ctp"), declarations(controller, "Sub/view_all"))
    }

    fun `test a setTemplatePath in a branch keeps the template in the controller's directory`() {
        val controller = controller("Widgets", members = """
            public function index() {
                if (${'$'}this->request->is('ajax')) {
                    ${'$'}this->viewBuilder()->setTemplatePath('Gadgets');
                }
                ${'$'}this->viewBuilder()->setTemplate('viewAll');
            }
        """.trimIndent())
        val moved = template("Gadgets/view_all")
        val unmoved = template("Widgets/view_all")

        assertEquals(setOf("Controllers: WidgetsController::index()"), navigation.related(moved))
        assertEquals(setOf("Controllers: WidgetsController::index()"), navigation.related(unmoved))
        assertEquals(
            setOf("Gadgets/view_all.ctp", "Widgets/view_all.ctp"),
            markedTemplates(thisOfCall(controller, "setTemplate"))
        )
        assertEquals(
            setOf("Gadgets/view_all.ctp", "Widgets/view_all.ctp"),
            declarations(controller, "viewAll")
        )
    }

    fun `test setTemplatePath leaves a setTemplate name with a plugin prefix alone`() {
        val controller = controller("Widgets", members = """
            public function index() {
                ${'$'}this->viewBuilder()->setTemplatePath('Gadgets');
                ${'$'}this->viewBuilder()->setTemplate('TestPlugin.TestController/index');
            }
        """.trimIndent())
        template("TestController/index", directory = "cake3/vendor/test/test_plugin/src/Template")
        val underPath = template("Gadgets/TestPlugin.TestController/index")

        assertEmpty(navigation.related(underPath))
        assertEquals(
            setOf("vendor/test/test_plugin/src/Template/TestController/index.ctp"),
            pluginDeclarations(controller, "TestPlugin.TestController/index")
        )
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
            setOf("Gadgets/view_all.ctp", "Gizmos/view_all.ctp"),
            markedTemplates(methodName(controller, "index"))
        )
    }

    fun `test setTemplatePath in another action does not apply`() {
        val controller = controller("Widgets", members = """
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
        assertEquals(setOf("Widgets/view_all.ctp"), markedTemplates(thisOfCall(controller, "setTemplate")))
        assertEquals(setOf("Widgets/view_all.ctp"), declarations(controller, "viewAll"))
    }

    fun `test setTemplatePath in another action does not apply to a render call`() {
        val controller = controller("Widgets", members = """
            public function index() {
                ${'$'}this->render('viewAll');
            }
            public function other() {
                ${'$'}this->viewBuilder()->setTemplatePath('Gadgets');
            }
        """.trimIndent())
        val moved = template("Gadgets/view_all")
        val unmoved = template("Widgets/view_all")

        assertEmpty(navigation.related(moved))
        assertEquals(setOf("Controllers: WidgetsController::index()"), navigation.related(unmoved))
        assertEquals(setOf("Widgets/view_all.ctp"), markedTemplates(thisOfCall(controller, "render")))
        assertEquals(setOf("Widgets/view_all.ctp"), declarations(controller, "viewAll"))
    }

    fun `test the action's default template under the path is kept beside a setTemplate in a branch`() {
        val controller = controller("Widgets", members = """
            public function index() {
                ${'$'}this->viewBuilder()->setTemplatePath('Gadgets');
                if (${'$'}this->request->is('ajax')) {
                    ${'$'}this->viewBuilder()->setTemplate('viewAll');
                }
            }
        """.trimIndent())
        val chosen = template("Gadgets/view_all")
        val default = template("Gadgets/index")

        assertEquals(setOf("Controllers: WidgetsController::index()"), navigation.related(chosen))
        assertEquals(setOf("Controllers: WidgetsController::index()"), navigation.related(default))
        assertEquals(
            setOf("Gadgets/view_all.ctp", "Gadgets/index.ctp"),
            markedTemplates(methodName(controller, "index"))
        )
        assertEquals(setOf("Gadgets/view_all.ctp"), markedTemplates(thisOfCall(controller, "setTemplate")))
        assertEquals(setOf("Gadgets/view_all.ctp"), declarations(controller, "viewAll"))
    }

    fun `test a chained setTemplatePath applies to the action's other templates`() {
        val controller = controller("Widgets", members = """
            public function index() {
                ${'$'}this->viewBuilder()->setTemplatePath('Gadgets')->setTemplate('viewAll');
                if (${'$'}this->request->is('ajax')) {
                    ${'$'}this->viewBuilder()->setTemplate('edit');
                }
            }
        """.trimIndent())
        val moved = template("Gadgets/edit")
        val unmoved = template("Widgets/edit")

        assertEquals(setOf("Controllers: WidgetsController::index()"), navigation.related(moved))
        assertEquals(setOf("Controllers: WidgetsController::index()"), navigation.related(unmoved))
        assertEquals(
            setOf("Gadgets/edit.ctp", "Widgets/edit.ctp"),
            markedTemplates(thisOfCall(controller, "setTemplate", "edit"))
        )
        assertEquals(setOf("Gadgets/edit.ctp", "Widgets/edit.ctp"), declarations(controller, "edit"))
    }

    // The keys of [names] in [file], the default first
    private fun keysOf(file: PsiFile, names: MethodTemplateNames): List<String> {
        // A class's templates are looked up only with a templates directory to render from:
        writeFile("$templatesDirectory/.keep", "")
        val settings = Settings.getInstance(project)
        return ClassTemplateLookup.of(project, settings, file)!!.templateKeysOf(names, settings).map { it.key }
    }

    // The default template of the setTemplate() call in [file], then the others
    private fun setTemplateNames(file: PsiFile): List<String> {
        val call = PsiTreeUtil.findChildrenOfType(file, MethodReference::class.java).first { it.name == "setTemplate" }
        return keysOf(file, actionNamesFromViewBuilderCall(call)!!)
    }

    fun `test the last setTemplatePath is the default for a setTemplate`() {
        val controller = controller("Widgets", members = """
            public function index() {
                ${'$'}this->viewBuilder()->setTemplatePath('Gadgets');
                ${'$'}this->viewBuilder()->setTemplatePath('Gizmos');
                ${'$'}this->viewBuilder()->setTemplate('viewAll');
            }
        """.trimIndent())
        assertEquals(listOf("Gizmos/view_all", "Gadgets/view_all", "Widgets/view_all"), setTemplateNames(controller))
    }

    fun `test the last chained setTemplatePath is the default for a setTemplate`() {
        val controller = controller("Widgets", members = """
            public function index() {
                ${'$'}this->viewBuilder()->setTemplatePath('Gadgets')->setTemplatePath('Gizmos')->setTemplate('viewAll');
            }
        """.trimIndent())
        assertEquals(listOf("Gizmos/view_all", "Gadgets/view_all", "Widgets/view_all"), setTemplateNames(controller))
    }

    // The default template of the method [name] in [file] when it is not an action, then the others
    private fun nonActionTemplateNames(file: PsiFile, name: String): List<String> {
        val method = PsiTreeUtil.findChildrenOfType(file, Method::class.java).first { it.name == name }
        return keysOf(file, actionNamesFromControllerMethod(method, isAction = false)!!)
    }

    fun `test the last setTemplate is the default of a method that is not an action`() {
        val controller = controller("Widgets", members = """
            protected function pick() {
                ${'$'}this->viewBuilder()->setTemplate('first');
                ${'$'}this->viewBuilder()->setTemplate('second');
            }
        """.trimIndent())
        assertEquals(listOf("Widgets/second", "Widgets/first"), nonActionTemplateNames(controller, "pick"))
    }

    fun `test the last chained setTemplate is the default of a method that is not an action`() {
        val controller = controller("Widgets", members = """
            protected function pick() {
                ${'$'}this->viewBuilder()->setTemplate('first')->setTemplate('second');
            }
        """.trimIndent())
        assertEquals(listOf("Widgets/second", "Widgets/first"), nonActionTemplateNames(controller, "pick"))
    }

    fun `test the marker of a chain shows its last setTemplate`() {
        val controller = controller("Widgets", members = """
            public function index() {
                ${'$'}this->viewBuilder()->setTemplate('first')->setTemplate('second');
            }
        """.trimIndent())
        template("Widgets/first")
        template("Widgets/second")
        assertEquals(setOf("Widgets/second.ctp"), markedTemplates(thisOfCall(controller, "setTemplate", "second")))
    }

    // The default template of the action [name] in [file], then the others
    private fun actionTemplateNames(file: PsiFile, name: String): List<String> {
        val method = PsiTreeUtil.findChildrenOfType(file, Method::class.java).first { it.name == name }
        return keysOf(file, actionNamesFromControllerMethod(method, isAction = true)!!)
    }

    fun `test an interpolated setTemplatePath adds no path`() {
        val controller = controller(
            "Widgets",
            members = "public function viewAll() { \$this->viewBuilder()->setTemplatePath(\"x_\$y\"); }"
        )
        assertEquals(listOf("Widgets/view_all"), actionTemplateNames(controller, "viewAll"))
    }

    fun `test an interpolated setTemplatePath after a known one leaves the known one the default`() {
        val controller = controller("Widgets", members = """
            public function index() {
                ${'$'}this->viewBuilder()->setTemplatePath('Gadgets');
                ${'$'}this->viewBuilder()->setTemplatePath("x_${'$'}y");
                ${'$'}this->viewBuilder()->setTemplate('viewAll');
            }
        """.trimIndent())
        assertEquals(listOf("Gadgets/view_all", "Widgets/view_all"), setTemplateNames(controller))
    }

    fun `test an interpolated setTemplate after a known one leaves the known one the default`() {
        val controller = controller("Widgets", members = """
            protected function pick() {
                ${'$'}this->viewBuilder()->setTemplate('first');
                ${'$'}this->viewBuilder()->setTemplate("x_${'$'}y");
            }
        """.trimIndent())
        assertEquals(listOf("Widgets/first"), nonActionTemplateNames(controller, "pick"))
    }

    fun `test an interpolated setTemplate gets no marker`() {
        val controller = controller("Widgets", members = """
            public function index() {
                ${'$'}this->viewBuilder()->setTemplate("x_${'$'}y");
            }
        """.trimIndent())
        assertEmpty(calculateLineMarkers(thisOfCall(controller, "setTemplate"), ControllerMethodLineMarker::class))
    }

    fun `test a chain ending in an interpolated setTemplate gets no marker`() {
        val controller = controller("Widgets", members = """
            public function index() {
                ${'$'}this->viewBuilder()->setTemplate('first')->setTemplate("x_${'$'}y");
            }
        """.trimIndent())
        template("Widgets/first")
        assertEmpty(calculateLineMarkers(thisOfCall(controller, "setTemplate"), ControllerMethodLineMarker::class))
    }

    fun `test an interpolated render in a controller gets no marker`() {
        val controller = controller("Widgets", members = """
            public function index() {
                ${'$'}this->render("report_${'$'}type");
            }
        """.trimIndent())
        assertEmpty(calculateLineMarkers(thisOfCall(controller, "render"), ControllerMethodLineMarker::class))
    }

    fun `test goto on an interpolated setTemplate gives no targets`() {
        configure(controller("Widgets", members = """
            public function index() {
                ${'$'}this->viewBuilder()->setTemplate("x<caret>_${'$'}y");
            }
        """.trimIndent()))
        assertNoGotoTargets<TemplateGotoDeclarationHandler>()
    }
}
