package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.view.CreateCellChoices
import com.daveme.chocolateCakePHP.view.MissingCellInspection
import com.daveme.chocolateCakePHP.view.createCellChoicesInTests
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.psi.PsiFile

class MissingCellInspectionTest : Cake5BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake5/src5/Controller/AppController.php",
            "cake5/src5/View/AppView.php",
            "cake5/src5/View/Cell/InventoryCell.php",
            "cake5/vendor/test/test_plugin/src/View/Cell/WidgetCell.php",
        )
        myFixture.enableInspections(MissingCellInspection())
    }

    override fun tearDown() {
        try {
            createCellChoicesInTests = null
        } finally {
            super.tearDown()
        }
    }

    private fun applyFix(file: PsiFile, name: String) {
        configure(file)
        myFixture.launchAction(myFixture.findSingleIntention(name))
    }

    private fun textOf(path: String): String? =
        myFixture.findFileInTempDir(path)?.let { String(it.contentsToByteArray()).trim() }

    private val gadgetClass = """
        <?php
        declare(strict_types=1);

        namespace App\View\Cell;

        use Cake\View\Cell;

        class GadgetCell extends Cell
        {
            public function display(): void
            {
            }
        }
    """.trimIndent()

    // The highlighted text and the message of each missing cell warning:
    private fun warnings(file: PsiFile): List<Pair<String, String>> {
        configure(file)
        return myFixture.doHighlighting(HighlightSeverity.WARNING)
            .filter { it.description?.startsWith("Cell class") == true }
            .map { it.text to it.description }
    }

    private fun movieTemplate(code: String): PsiFile =
        template("Movie/index", code)

    fun `test a missing app cell is highlighted`() {
        assertEquals(
            listOf("'Gadget'" to "Cell class 'App\\View\\Cell\\GadgetCell' not found"),
            warnings(movieTemplate("echo \$this->cell('Gadget');"))
        )
    }

    fun `test a missing plugin cell is highlighted`() {
        assertEquals(
            listOf("'TestPlugin.Gadget::summary'" to "Cell class 'TestPlugin\\View\\Cell\\GadgetCell' not found"),
            warnings(movieTemplate("echo \$this->cell('TestPlugin.Gadget::summary');"))
        )
    }

    fun `test nothing is highlighted when CakePHP 3 and later is not enabled`() {
        updateSettings {
            autoDetect = false
            cake3ForceEnabled = false
        }
        assertEmpty(warnings(movieTemplate("echo \$this->cell('Gadget');")))
    }

    fun `test an existing cell is not highlighted`() {
        assertEmpty(warnings(movieTemplate("echo \$this->cell('Inventory');\necho \$this->cell('TestPlugin.Widget');")))
    }

    fun `test a missing cell in a helper is highlighted`() {
        template("Movie/index")
        val helper = writeFile(
            "cake5/src5/View/Helper/GadgetHelper.php",
            """
            <?php
            namespace App\View\Helper;

            class GadgetHelper extends \Cake\View\Helper
            {
                public function show(): string
                {
                    return (string)${'$'}this->_View->cell('Gadget');
                }
            }
            """.trimIndent()
        )
        assertEquals(listOf("'Gadget'" to "Cell class 'App\\View\\Cell\\GadgetCell' not found"), warnings(helper))
    }

    fun `test a missing cell in a view class is highlighted`() {
        template("Movie/index")
        val view = writeFile(
            "cake5/src5/View/GadgetView.php",
            """
            <?php
            namespace App\View;

            class GadgetView extends AppView
            {
                public function show(): string
                {
                    return (string)${'$'}this->cell('Gadget');
                }
            }
            """.trimIndent()
        )
        assertEquals(listOf("'Gadget'" to "Cell class 'App\\View\\Cell\\GadgetCell' not found"), warnings(view))
    }

    fun `test a cell method on a class without cells is not highlighted`() {
        template("Movie/index")
        val other = writeFile(
            "cake5/src5/Lib/Grid.php",
            """
            <?php
            namespace App\Lib;

            class Grid
            {
                public function cell(string ${'$'}name): string { return ${'$'}name; }

                public function show(): string
                {
                    return ${'$'}this->cell('Gadget');
                }
            }
            """.trimIndent()
        )
        assertEmpty(warnings(other))
    }

    fun `test the fix creates the class and its template`() {
        applyFix(movieTemplate("echo \$this->cell('Gad<caret>get');"), "Create cell 'Gadget'...")
        assertEquals(gadgetClass, textOf("cake5/src5/View/Cell/GadgetCell.php"))
        assertEquals("<?php", textOf("cake5/templates/cell/Gadget/display.php"))
        val editor = FileEditorManager.getInstance(project).selectedTextEditor!!
        assertEquals("GadgetCell.php", editor.virtualFile.name)
        val caretLine = editor.document.getLineNumber(editor.caretModel.offset)
        assertEquals("    public function display(): void", editor.document.text.lines()[caretLine - 1])
    }

    fun `test the fix creates the action the call names`() {
        applyFix(movieTemplate("echo \$this->cell('Gad<caret>get::showAll');"), "Create cell 'Gadget'...")
        assertTrue(textOf("cake5/src5/View/Cell/GadgetCell.php")!!.contains("public function showAll(): void"))
        assertNotNull(textOf("cake5/templates/cell/Gadget/show_all.php"))
    }

    fun `test the fix with the template unchecked creates only the class`() {
        createCellChoicesInTests = { cell ->
            CreateCellChoices.defaultsOf(cell).let { it.copy(templates = it.templates.map { t -> t.copy(create = false) }) }
        }
        applyFix(movieTemplate("echo \$this->cell('Gad<caret>get');"), "Create cell 'Gadget'...")
        assertEquals(gadgetClass, textOf("cake5/src5/View/Cell/GadgetCell.php"))
        assertNull(textOf("cake5/templates/cell/Gadget/display.php"))
    }

    fun `test the fix uses an edited class path`() {
        createCellChoicesInTests = { cell -> CreateCellChoices.defaultsOf(cell).copy(classPath = "cake5/lib/GadgetCell.php") }
        applyFix(movieTemplate("echo \$this->cell('Gad<caret>get');"), "Create cell 'Gadget'...")
        assertEquals(gadgetClass, textOf("cake5/lib/GadgetCell.php"))
        assertNull(textOf("cake5/src5/View/Cell/GadgetCell.php"))
    }

    fun `test the fix leaves an existing template alone`() {
        template("cell/Gadget/display", "echo 'kept';")
        applyFix(movieTemplate("echo \$this->cell('Gad<caret>get');"), "Create cell 'Gadget'...")
        assertEquals(gadgetClass, textOf("cake5/src5/View/Cell/GadgetCell.php"))
        assertEquals("<?php\necho 'kept';", textOf("cake5/templates/cell/Gadget/display.php"))
    }

    fun `test the fix creates a plugin cell in its plugin`() {
        applyFix(movieTemplate("echo \$this->cell('TestPlugin.Gad<caret>get');"), "Create cell 'TestPlugin.Gadget'...")
        val text = textOf("cake5/vendor/test/test_plugin/src/View/Cell/GadgetCell.php")!!
        assertTrue(text.contains("namespace TestPlugin\\View\\Cell;"))
        assertNotNull(textOf("cake5/vendor/test/test_plugin/templates/cell/Gadget/display.php"))
    }

    fun `test the fix creates an unprefixed cell called in a plugin's template in the app`() {
        val file = template("Movie/index", "echo \$this->cell('Gad<caret>get');", "cake5/vendor/test/test_plugin/templates")
        applyFix(file, "Create cell 'Gadget'...")
        assertEquals(gadgetClass, textOf("cake5/src5/View/Cell/GadgetCell.php"))
        assertNotNull(textOf("cake5/templates/cell/Gadget/display.php"))
        assertNull(textOf("cake5/vendor/test/test_plugin/src/View/Cell/GadgetCell.php"))
    }

    fun `test the fix creates a nested cell under its path`() {
        applyFix(movieTemplate("echo \$this->cell('Admin/Sh<caret>elf');"), "Create cell 'Admin/Shelf'...")
        val text = textOf("cake5/src5/View/Cell/Admin/ShelfCell.php")!!
        assertTrue(text.contains("namespace App\\View\\Cell\\Admin;"))
        assertTrue(text.contains("class ShelfCell extends Cell"))
        assertNotNull(textOf("cake5/templates/cell/Admin/Shelf/display.php"))
    }

    fun `test the fix gives the action a parameter for each data key`() {
        applyFix(movieTemplate("echo \$this->cell('Gad<caret>get', ['id' => 42]);"), "Create cell 'Gadget'...")
        assertTrue(textOf("cake5/src5/View/Cell/GadgetCell.php")!!.contains("public function display(\$id): void"))
    }

    fun `test a cell whose action is not an identifier is highlighted without a fix`() {
        val file = movieTemplate("echo \$this->cell('Gad<caret>get::show-all');")
        assertEquals(1, warnings(file).size)
        assertEmpty(myFixture.filterAvailableIntentions("Create cell"))
    }

    fun `test a cell whose action is a framework cell method is highlighted without a fix`() {
        val file = movieTemplate("echo \$this->cell('Gad<caret>get::render');")
        assertEquals(1, warnings(file).size)
        assertEmpty(myFixture.filterAvailableIntentions("Create cell"))
    }
}
