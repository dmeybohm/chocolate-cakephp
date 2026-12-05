package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.controller.ControllerMethodLineMarker
import com.daveme.chocolateCakePHP.test.ViewNavigation
import com.daveme.chocolateCakePHP.view.ToggleBetweenControllerAndViewAction
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.TestActionEvent
import com.jetbrains.php.lang.psi.elements.Method

class CellActionMethodTest : Cake5BaseTestCase() {

    private val cellDirectory = "cake5/src5/View/Cell"
    private val cellTemplatesDirectory = "cell/Lamp"
    private val templatesRoot = "/cake5/templates/"

    private val navigation by lazy { ViewNavigation(myFixture) }

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake5/src5/Controller/AppController.php",
            "cake5/src5/View/AppView.php",
        )
    }

    // A cell with a `redirect()` action and an `initialize()` hook, with the caret in [caretIn]
    private fun lampCell(caretIn: String = ""): PsiFile {
        fun caret(name: String) = if (name == caretIn) "<caret>" else ""
        return writeFile("$cellDirectory/LampCell.php", """
            <?php
            namespace App\View\Cell;

            use Cake\View\Cell;

            class LampCell extends Cell
            {
                public function initialize(): void {
                    ${'$'}glow = 1;${caret("initialize")}
                    ${'$'}this->set(compact('glow'));
                }

                public function display(): void {}

                public function redirect(): void {
                    ${'$'}beam = 'on';${caret("redirect")}
                    ${'$'}this->set(compact('beam'));
                }
            }
        """.trimIndent())
    }

    private fun lampTemplate(name: String, code: String = "echo 1;") =
        template("$cellTemplatesDirectory/$name", code)

    private fun methodName(file: PsiFile, name: String): PsiElement =
        PsiTreeUtil.findChildrenOfType(file, Method::class.java).single { it.name == name }.nameIdentifier!!

    private fun markers(element: PsiElement) =
        calculateLineMarkers(element, ControllerMethodLineMarker::class)

    private fun markedTemplates(element: PsiElement): Set<String> =
        gotoRelatedItems(markers(element).single())
            .mapNotNull { (it.element as? PsiFile)?.virtualFile?.path?.substringAfter(templatesRoot) }
            .toSet()

    // Performs the toggle action at the caret of [file], and returns the templates it opened
    private fun toggledTemplates(file: PsiFile): List<String> {
        configure(file)
        val action = ToggleBetweenControllerAndViewAction()
        val context = SimpleDataContext.builder()
            .add(CommonDataKeys.PROJECT, project)
            .add(CommonDataKeys.EDITOR, myFixture.editor)
            .add(CommonDataKeys.VIRTUAL_FILE, file.virtualFile)
            .build()
        action.actionPerformed(TestActionEvent.createTestEvent(action, context))
        return FileEditorManager.getInstance(project).openFiles
            .filter { it.path.contains(templatesRoot) }
            .map { it.path.substringAfter(templatesRoot) }
    }

    private fun cellActionsRelatedTo(file: PsiFile): List<String> =
        navigation.relatedElements(file).filterIsInstance<Method>().map { it.name }

    fun `test a cell method named like a Controller method has its default template`() {
        val cell = lampCell()
        val template = lampTemplate("redirect")

        assertEquals(listOf("redirect"), cellActionsRelatedTo(template))
        val marked = markedTemplates(methodName(cell, "redirect"))
        assertEquals(1, marked.size)
        assertTrue(marked.single().endsWith("Lamp/redirect.${template.virtualFile.extension}"))
    }

    fun `test a cell's initialize has no default template`() {
        val cell = lampCell()
        val template = lampTemplate("initialize")

        assertEmpty(cellActionsRelatedTo(template))
        assertEmpty(markers(methodName(cell, "initialize")))
    }

    fun `test a cell method named like a Controller method has its variables`() {
        lampCell()
        configure(lampTemplate("redirect", "\$local = 1;\necho \$<caret>"))
        val result = completions()
        assertContainsElements(result, "\$beam")
        assertDoesntContain(result, "\$glow")
    }

    fun `test a cell's initialize has no variables of its own`() {
        lampCell()
        configure(lampTemplate("initialize", "\$local = 1;\n\$other = 2;\necho \$<caret>"))
        assertDoesntContain(completions(), "\$glow")
    }

    fun `test the toggle action goes from a cell method named like a Controller method`() {
        val template = lampTemplate("redirect")
        val opened = toggledTemplates(lampCell(caretIn = "redirect"))
        assertEquals(listOf(template.virtualFile.path.substringAfter(templatesRoot)), opened)
    }

    fun `test the toggle action does nothing in a cell's initialize`() {
        lampTemplate("initialize")
        assertEmpty(toggledTemplates(lampCell(caretIn = "initialize")))
    }

    fun `test a cell method named like a Controller method is completed`() {
        lampCell()
        configure(template("Movie/artist", "echo \$this->cell('Lamp::<caret>');"))
        val result = completions()
        assertContainsElements(result, "Lamp::redirect", "Lamp::display")
        assertDoesntContain(result, "Lamp::initialize")
    }

}
