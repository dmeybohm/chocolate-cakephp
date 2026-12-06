package com.daveme.chocolateCakePHP.test.cake4

class CellCompletionTest : Cake4BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake4/src4/Controller/AppController.php",
            "cake4/src4/View/Cell/InventoryCell.php",
            "cake4/src4/View/Cell/Admin/ReportCell.php",
            "cake4/vendor/test/test_plugin/src/View/Cell/WidgetCell.php",
        )
    }

    private fun cellCompletions(argument: String): List<String> =
        completionsInView("Movie/artist", "echo \$this->cell('$argument');")

    private fun cell(name: String, body: String, parent: String = "Cell") {
        writeFile("cake4/src4/View/Cell/${name}Cell.php", """
        <?php
        namespace App\View\Cell;

        use Cake\View\Cell;

        class ${name}Cell extends $parent
        {
            $body
        }
        """.trimIndent())
    }

    fun `test cell names and actions are completed`() {
        val result = cellCompletions("<caret>")
        assertContainsElements(result,
            "Inventory", "Inventory::compact",
            "Admin/Report", "Admin/Report::monthly",
            "TestPlugin.Widget", "TestPlugin.Widget::featured",
        )
        assertDoesntContain(result, "Inventory::display", "Inventory::initialize", "Inventory::render")
    }

    fun `test a cell without display offers only its actions`() {
        cell("Framed", """
            public function top() {}
            public function side() {}
        """)
        val result = cellCompletions("<caret>")
        assertContainsElements(result, "Framed::top", "Framed::side")
        assertDoesntContain(result, "Framed")
    }

    fun `test plugin and nested cell actions are completed after their prefix`() {
        assertContainsElements(cellCompletions("TestPlugin.<caret>"), "TestPlugin.Widget", "TestPlugin.Widget::featured")
        assertContainsElements(cellCompletions("Admin/<caret>"), "Admin/Report", "Admin/Report::monthly")
    }

    fun `test part of an action is completed`() {
        configure(template("Movie/artist", "echo \$this->cell('Inventory::com<caret>');"))
        insertedCompletion()
        myFixture.checkResult("<?php\necho \$this->cell('Inventory::compact');\n")
    }

    fun `test an inherited action is offered`() {
        cell("Lamp", """
            public function display() {}
            public function own() {}
        """)
        cell("Sconce", "", parent = "LampCell")
        assertContainsElements(cellCompletions("<caret>"), "Sconce", "Sconce::own")
    }

    fun `test data keys are not completed`() {
        configure(template("Movie/artist", "echo \$this->cell('TestPlugin.Widget::featured', ['<caret>']);"))
        assertNoCompletions()
    }

}
