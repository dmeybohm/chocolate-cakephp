package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.view.MissingCellInspection
import com.intellij.lang.annotation.HighlightSeverity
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
}
