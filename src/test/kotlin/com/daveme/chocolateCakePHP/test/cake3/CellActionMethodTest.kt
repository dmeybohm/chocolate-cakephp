package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.controller.ControllerMethodLineMarker
import com.daveme.chocolateCakePHP.test.ViewNavigation
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.jetbrains.php.lang.psi.elements.Method

class CellActionMethodTest : Cake3BaseTestCase() {

    private val cellDirectory = "cake3/src/View/Cell"
    private val templatesRoot = "/cake3/src/Template/"

    private val navigation by lazy { ViewNavigation(myFixture) }

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake3/src/Controller/AppController.php",
            "cake3/src/View/AppView.php",
        )
    }

    // A cell with a `redirect()` action and an `initialize()` hook, with the caret in [caretIn]
    private fun cellWithHook(caretIn: String = ""): PsiFile {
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

    private fun markers(element: PsiElement) =
        calculateLineMarkers(element, ControllerMethodLineMarker::class)

    private fun markedTemplates(element: PsiElement): Set<String> =
        gotoRelatedItems(markers(element).single())
            .mapNotNull { (it.element as? PsiFile)?.virtualFile?.path?.substringAfter(templatesRoot) }
            .toSet()

    private fun cellActionsRelatedTo(file: PsiFile): List<String> =
        navigation.relatedElements(file).filterIsInstance<Method>().map { it.name }

    fun `test a cell method named like a Controller method has its default template`() {
        val cell = cellWithHook()
        val template = template("Cell/Lamp/redirect")

        assertEquals(listOf("redirect"), cellActionsRelatedTo(template))
        val marked = markedTemplates(methodName(cell, "redirect"))
        assertEquals(1, marked.size)
        assertTrue(marked.single().endsWith("Lamp/redirect.${template.virtualFile.extension}"))
    }

    fun `test a cell's initialize has no default template`() {
        val cell = cellWithHook()
        val template = template("Cell/Lamp/initialize")

        assertEmpty(cellActionsRelatedTo(template))
        assertEmpty(markers(methodName(cell, "initialize")))
    }

    fun `test a cell method named like a Controller method has its variables`() {
        cellWithHook()
        configure(template("Cell/Lamp/redirect", "\$local = 1;\necho \$<caret>"))
        val result = completions()
        assertContainsElements(result, "\$beam")
        assertDoesntContain(result, "\$glow")
    }

    fun `test a cell's initialize has no variables of its own`() {
        cellWithHook()
        configure(template("Cell/Lamp/initialize", "\$local = 1;\n\$other = 2;\necho \$<caret>"))
        assertDoesntContain(completions(), "\$glow")
    }

    fun `test the toggle action goes from a cell method named like a Controller method`() {
        val template = template("Cell/Lamp/redirect")
        val opened = navigation.toggledTemplates(cellWithHook(caretIn = "redirect"), templatesRoot)
        assertEquals(listOf(template.virtualFile.path.substringAfter(templatesRoot)), opened)
    }

    fun `test the toggle action does nothing in a cell's initialize`() {
        template("Cell/Lamp/initialize")
        assertEmpty(navigation.toggledTemplates(cellWithHook(caretIn = "initialize"), templatesRoot))
    }

    fun `test a cell method named like a Controller method is completed`() {
        cellWithHook()
        configure(template("Movie/artist", "echo \$this->cell('Lamp::<caret>');"))
        val result = completions()
        assertContainsElements(result, "Lamp::redirect", "Lamp::display")
        assertDoesntContain(result, "Lamp::initialize")
    }

}
