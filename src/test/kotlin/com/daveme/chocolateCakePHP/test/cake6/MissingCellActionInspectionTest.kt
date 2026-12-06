package com.daveme.chocolateCakePHP.test.cake6

import com.daveme.chocolateCakePHP.view.MissingCellActionInspection
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.psi.PsiFile

class MissingCellActionInspectionTest : Cake6BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake6/src6/Controller/AppController.php",
            "cake6/src6/View/AppView.php",
            "cake6/src6/View/Cell/InventoryCell.php",
        )
        myFixture.enableInspections(MissingCellActionInspection())
    }

    private val lampPath = "cake6/src6/View/Cell/LampCell.php"

    // The highlighted text and the message of each missing cell action warning:
    private fun warnings(file: PsiFile): List<Pair<String, String>> {
        configure(file)
        return myFixture.doHighlighting(HighlightSeverity.WARNING)
            .filter { it.description?.startsWith("Cell action") == true }
            .map { it.text to it.description }
    }

    fun `test a missing action is highlighted`() {
        assertEquals(
            listOf("'Inventory::summary'" to "Cell action 'InventoryCell::summary()' not found"),
            warnings(template("Movie/index", "echo \$this->cell('Inventory::summary');"))
        )
    }

    fun `test a missing action whose template exists is highlighted`() {
        template("cell/Inventory/summary")
        assertEquals(1, warnings(template("Movie/index", "echo \$this->cell('Inventory::summary');")).size)
    }

    fun `test a bare name without display is highlighted`() {
        cell("Lamp")
        assertEquals(
            listOf("'Lamp'" to "Cell action 'LampCell::display()' not found"),
            warnings(template("Movie/index", "echo \$this->cell('Lamp');"))
        )
    }

    fun `test an existing action is not highlighted`() {
        assertEmpty(warnings(template("Movie/index", "echo \$this->cell('Inventory::compact');\necho \$this->cell('Inventory');")))
    }

    fun `test an inherited action is not highlighted`() {
        writeFile("cake6/src6/View/Cell/BaseLampCell.php",
            "<?php\nnamespace App\\View\\Cell;\n\nclass BaseLampCell extends \\Cake\\View\\Cell\n{\n    public function summary() {}\n}\n")
        cell("Lamp", parent = "BaseLampCell")
        assertEmpty(warnings(template("Movie/index", "echo \$this->cell('Lamp::summary');")))
    }

    fun `test a protected action is not highlighted`() {
        cell("Lamp", "    protected function summary() {}")
        assertEmpty(warnings(template("Movie/index", "echo \$this->cell('Lamp::summary');")))
    }

    fun `test a private action is not highlighted`() {
        cell("Lamp", "    private function summary() {}")
        assertEmpty(warnings(template("Movie/index", "echo \$this->cell('Lamp::summary');")))
    }

    fun `test a static action is not highlighted`() {
        cell("Lamp", "    public static function summary() {}")
        assertEmpty(warnings(template("Movie/index", "echo \$this->cell('Lamp::summary');")))
    }

    fun `test an empty action is not highlighted`() {
        cell("Lamp")
        assertEmpty(warnings(template("Movie/index", "echo \$this->cell('Lamp::');")))
    }

    fun `test a name with a second action separator is not highlighted`() {
        assertEmpty(warnings(template("Movie/index", "echo \$this->cell('Inventory::compact::extra');")))
    }

    fun `test a missing class is not highlighted`() {
        assertEmpty(warnings(template("Movie/index", "echo \$this->cell('Gadget::summary');")))
    }

    fun `test a class whose parent cannot be resolved is not highlighted`() {
        cell("Lamp", parent = "\\Unknown\\BaseCell")
        assertEmpty(warnings(template("Movie/index", "echo \$this->cell('Lamp::summary');")))
    }

    fun `test the fix adds the method and opens it`() {
        configure(template("Movie/index", "echo \$this->cell('Inven<caret>tory::summary', ['id' => 1]);"))
        myFixture.launchAction(myFixture.findSingleIntention("Create cell action 'summary'"))
        assertTrue(textOf("cake6/src6/View/Cell/InventoryCell.php")!!.contains("public function summary(\$id): void"))
        val editor = FileEditorManager.getInstance(project).selectedTextEditor!!
        assertEquals("InventoryCell.php", editor.virtualFile.name)
        val caretLine = editor.document.getLineNumber(editor.caretModel.offset)
        assertEquals("    public function summary(\$id): void", editor.document.text.lines()[caretLine - 1])
        assertEmpty(warnings(myFixture.file))
    }

    fun `test an action that is not an identifier is highlighted without a fix`() {
        val file = template("Movie/index", "echo \$this->cell('Inven<caret>tory::show-all');")
        assertEquals(1, warnings(file).size)
        assertEmpty(myFixture.filterAvailableIntentions("Create cell action"))
    }

    fun `test a read-only class is highlighted without a fix`() {
        val file = template("Movie/index", "echo \$this->cell('Cake/Te<caret>st::summary');")
        writeFile("cake6/src6/View/Cell/Cake/TestCell.php",
            "<?php\nnamespace App\\View\\Cell\\Cake;\n\nclass TestCell extends \\Cake\\View\\Cell\n{\n}\n")
        val virtualFile = myFixture.findFileInTempDir("cake6/src6/View/Cell/Cake/TestCell.php")!!
        com.intellij.openapi.application.WriteAction.run<Exception> { virtualFile.isWritable = false }
        assertEquals(1, warnings(file).size)
        assertEmpty(myFixture.filterAvailableIntentions("Create cell action"))
    }
}
