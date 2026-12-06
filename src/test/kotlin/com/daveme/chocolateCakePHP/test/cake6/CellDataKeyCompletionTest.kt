package com.daveme.chocolateCakePHP.test.cake6

class CellDataKeyCompletionTest : Cake6BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake6/src6/Controller/AppController.php",
            "cake6/src6/View/AppView.php",
            "cake6/src6/View/Cell/InventoryCell.php",
            "cake6/src6/View/Cell/Admin/ReportCell.php",
            "cake6/vendor/test/test_plugin/src/View/Cell/WidgetCell.php",
            "cake6/templates/Movie/artist.php",
        )
        writeFile("cake6/src6/View/Cell/ShelfCell.php", """
        <?php
        namespace App\View\Cell;

        use Cake\View\Cell;

        class ShelfCell extends Cell
        {
            public function display(string ${'$'}label, int ${'$'}rows = 1): void {}
            public function stack(string ...${'$'}items): void {}
        }
        """.trimIndent())
    }

    private fun openView(code: String) {
        configure(template("Movie/artist", code))
    }

    fun `test the parameters of an action are offered as keys`() {
        openView("echo \$this->cell('TestPlugin.Widget::featured', ['<caret>']);")
        val result = completions()
        assertSameElements(result, "title", "count", "framed")
        assertEquals("int", typeTextOf("count"))
    }

    fun `test a completed key gets an arrow`() {
        openView("echo \$this->cell('TestPlugin.Widget::featured', ['ti<caret>']);")
        insertedCompletion()
        myFixture.checkResult("<?php\necho \$this->cell('TestPlugin.Widget::featured', ['title' => <caret>]);\n")
    }

    fun `test a key written before an arrow gets no second arrow`() {
        openView("echo \$this->cell('TestPlugin.Widget::featured', ['ti<caret>' => 'Top']);")
        insertedCompletion()
        myFixture.checkResult("<?php\necho \$this->cell('TestPlugin.Widget::featured', ['title' => 'Top']);\n")
    }

    fun `test a parameter that already has a key is not offered again`() {
        openView("echo \$this->cell('TestPlugin.Widget::featured', ['title' => 'Top', '<caret>']);")
        assertSameElements(completions(), "count", "framed")
    }

    fun `test a positional value before the caret fills the first parameter`() {
        openView("echo \$this->cell('TestPlugin.Widget::featured', ['Top', '<caret>']);")
        assertSameElements(completions(), "count", "framed")
    }

    fun `test a bare name offers the parameters of display`() {
        openView("echo \$this->cell('Shelf', ['<caret>']);")
        assertSameElements(completions(), "label", "rows")
    }

    fun `test the keys of a nested cell action are offered`() {
        openView("echo \$this->cell('Admin/Report::monthly', ['<caret>']);")
        assertSameElements(completions(), "month")
    }

    fun `test a variadic parameter is not offered`() {
        openView("echo \$this->cell('Shelf::stack', ['<caret>']);")
        assertNoCompletions()
    }

    fun `test a missing action offers nothing`() {
        openView("echo \$this->cell('Shelf::nope', ['<caret>']);")
        assertNoCompletions()
    }

    fun `test a cell name that is not a literal offers nothing`() {
        openView("\$name = 'Shelf';\necho \$this->cell(\$name, ['<caret>']);")
        assertNoCompletions()
    }

}
