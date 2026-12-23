package com.daveme.chocolateCakePHP.test.cake6

import com.daveme.chocolateCakePHP.view.template.index.ViewFileIndexService
import com.daveme.chocolateCakePHP.view.template.index.ViewReferenceKind
import com.intellij.openapi.application.ReadAction
import com.jetbrains.php.lang.psi.elements.MethodReference

class CellReferenceIndexTest : Cake6BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake6/src6/Controller/AppController.php",
            "cake6/src6/Controller/MovieController.php",
            "cake6/src6/View/AppView.php",
            "cake6/src6/View/Cell/InventoryCell.php",
            "cake6/templates/cell/Inventory/display.php",
            "cake6/templates/cell/Inventory/compact.php",
        )
    }

    private fun referencesTo(key: String): List<String> = ReadAction.compute<List<String>, Nothing> {
        ViewFileIndexService.referencingElementsInSmartReadAction(project, key)
            .filter { it.kind == ViewReferenceKind.CELL_RENDER }
            .mapNotNull { (it.psiElement as? MethodReference)?.text }
    }

    fun `test cell call is indexed under the default template`() {
        configure(template("Movie/artist", """
        echo ${'$'}this->cell('Inventory');
        """.trimIndent()))
        assertEquals(listOf("\$this->cell('Inventory')"), referencesTo("cell/Inventory/display"))
    }

    fun `test cell call with an action is indexed under the action template`() {
        configure(template("Movie/artist", """
        echo ${'$'}this->cell('Inventory::compact', [5]);
        """.trimIndent()))
        assertEquals(listOf("\$this->cell('Inventory::compact', [5])"), referencesTo("cell/Inventory/compact"))
        assertEmpty(referencesTo("cell/Inventory/display"))
    }

    fun `test chained render is indexed under the rendered template only`() {
        configure(template("Movie/artist", """
        echo ${'$'}this->cell('Inventory')->render('compact');
        """.trimIndent()))
        assertEquals(listOf("\$this->cell('Inventory')->render('compact')"), referencesTo("cell/Inventory/compact"))
        assertEmpty(referencesTo("cell/Inventory/display"))
    }

    fun `test render on a variable assigned a cell is indexed`() {
        configure(template("Movie/artist", """
        ${'$'}cell = ${'$'}this->cell('Inventory');
        echo ${'$'}cell->render('compact');
        """.trimIndent()))
        assertEquals(listOf("\$cell->render('compact')"), referencesTo("cell/Inventory/compact"))
    }

    fun `test chained render without a template is indexed under the default template`() {
        configure(template("Movie/artist", """
        echo ${'$'}this->cell('Inventory')->render();
        """.trimIndent()))
        assertEquals(listOf("\$this->cell('Inventory')->render()"), referencesTo("cell/Inventory/display"))
    }

    fun `test render without a template on a variable is indexed under the default template`() {
        configure(template("Movie/artist", """
        ${'$'}cell = ${'$'}this->cell('Inventory::compact');
        echo ${'$'}cell->render();
        """.trimIndent()))
        assertEquals(listOf("\$cell->render()"), referencesTo("cell/Inventory/compact"))
    }

    fun `test chained render with an unresolved template keeps the cell call under the default template`() {
        configure(template("Movie/artist", """
        echo ${'$'}this->cell('Inventory')->render(${'$'}template);
        """.trimIndent()))
        assertEquals(listOf("\$this->cell('Inventory')"), referencesTo("cell/Inventory/display"))
    }

    fun `test cell assigned to a variable and rendered is indexed only under the rendered template`() {
        configure(template("Movie/artist", """
        ${'$'}cell = ${'$'}this->cell('Inventory');
        echo ${'$'}cell->render('compact');
        """.trimIndent()))
        assertEquals(listOf("\$cell->render('compact')"), referencesTo("cell/Inventory/compact"))
        assertEmpty(referencesTo("cell/Inventory/display"))
    }

    fun `test cell assigned to a variable and echoed is indexed under the default template`() {
        configure(template("Movie/artist", """
        ${'$'}cell = ${'$'}this->cell('Inventory');
        echo ${'$'}cell;
        """.trimIndent()))
        assertEquals(listOf("\$this->cell('Inventory')"), referencesTo("cell/Inventory/display"))
    }

    fun `test cell assigned to a variable echoed and then rendered keeps both usages`() {
        configure(template("Movie/artist", """
        ${'$'}cell = ${'$'}this->cell('Inventory');
        echo ${'$'}cell;
        echo ${'$'}cell->render('compact');
        """.trimIndent()))
        assertEquals(listOf("\$this->cell('Inventory')"), referencesTo("cell/Inventory/display"))
        assertEquals(listOf("\$cell->render('compact')"), referencesTo("cell/Inventory/compact"))
    }

    fun `test cell call through the view in a helper is indexed`() {
        configure(writeFile("cake6/src6/View/Helper/MovieFormatterHelper.php", """
        <?php
        namespace App\View\Helper;

        class MovieFormatterHelper extends \Cake\View\Helper
        {
            public function show() {
                return ${'$'}this->_View->cell('Inventory');
            }
        }
        """.trimIndent()))
        assertEquals(listOf("\$this->_View->cell('Inventory')"), referencesTo("cell/Inventory/display"))
    }

    fun `test cell call on another object is not indexed`() {
        configure(template("Movie/artist", """
        ${'$'}obj = new SomeOtherObject();
        echo ${'$'}obj->cell('Inventory');
        echo ${'$'}obj->render('compact');
        """.trimIndent()))
        assertEmpty(referencesTo("cell/Inventory/display"))
        assertEmpty(referencesTo("cell/Inventory/compact"))
    }

    fun `test variables of the calling template do not reach the cell template`() {
        configure(template("Movie/artist", """
        ${'$'}this->set('fromCaller', 1);
        echo ${'$'}this->cell('Inventory');
        """.trimIndent()))
        configure(template("cell/Inventory/display", """
        ${'$'}first = 1;
        ${'$'}second = 2;
        echo ${'$'}<caret>
        """.trimIndent()))
        val result = completions()
        assertDoesntContain(result, "\$fromCaller", "\$metadata")
    }

    fun `test chained render with an interpolated template keeps the cell call under the default template`() {
        configure(template("Movie/artist", """
        echo ${'$'}this->cell('Inventory')->render("compact_${'$'}x");
        """.trimIndent()))
        assertEquals(listOf("\$this->cell('Inventory')"), referencesTo("cell/Inventory/display"))
    }

    fun `test an interpolated cell name is not indexed`() {
        configure(template("Movie/artist", """
        echo ${'$'}this->cell("Inventory${'$'}x");
        """.trimIndent()))
        assertEmpty(referencesTo("cell/Inventory/display"))
    }
}
