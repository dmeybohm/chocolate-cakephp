package com.daveme.chocolateCakePHP.test.cake5

class CellCompletionTest : Cake5BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake5/src5/Controller/AppController.php",
            "cake5/src5/View/AppView.php",
            "cake5/src5/View/Cell/InventoryCell.php",
            "cake5/src5/View/Cell/Admin/ReportCell.php",
            "cake5/vendor/test/test_plugin/src/View/Cell/WidgetCell.php",
            "cake5/templates/Movie/artist.php",
        )
    }

    private fun cellCompletions(argument: String): List<String> =
        completionsInView("Movie/artist", "echo \$this->cell('$argument');")

    private fun cell(name: String, body: String, parent: String = "Cell") {
        writeFile("cake5/src5/View/Cell/${name}Cell.php", """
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
        assertDoesntContain(result, "Inventory::display")
    }

    fun `test a cell without display offers only its actions`() {
        cell("Framed", """
            public function top(): void {}
            public function side(): void {}
        """)
        val result = cellCompletions("<caret>")
        assertContainsElements(result, "Framed::top", "Framed::side")
        assertDoesntContain(result, "Framed")
    }

    fun `test framework and static methods are not offered`() {
        cell("Framed", """
            public function display(): void {}
            public static function helper(): void {}
            protected function hidden(): void {}
        """)
        val result = cellCompletions("<caret>")
        assertContainsElements(result, "Framed")
        assertDoesntContain(result,
            "Framed::helper", "Framed::hidden", "Framed::initialize", "Framed::render",
            "Inventory::initialize", "Inventory::render", "Inventory::set",
        )
    }

    fun `test names and actions show their class`() {
        cellCompletions("<caret>")
        assertEquals("App\\View\\Cell\\InventoryCell", typeTextOf("Inventory"))
        assertEquals("InventoryCell", typeTextOf("Inventory::compact"))
    }

    fun `test plugin cell names and actions are completed after the plugin prefix`() {
        val result = cellCompletions("TestPlugin.<caret>")
        assertContainsElements(result, "TestPlugin.Widget", "TestPlugin.Widget::featured")
    }

    fun `test nested cell actions are completed`() {
        val result = cellCompletions("Admin/<caret>")
        assertContainsElements(result, "Admin/Report", "Admin/Report::monthly")
    }

    fun `test cell actions are completed after the separator`() {
        val result = cellCompletions("Inventory::<caret>")
        assertContainsElements(result, "Inventory::display", "Inventory::compact")
        assertDoesntContain(result, "Inventory::initialize", "Inventory::render")
    }

    fun `test part of an action is completed`() {
        configure(template("Movie/artist", "echo \$this->cell('Inventory::com<caret>');"))
        insertedCompletion()
        myFixture.checkResult("<?php\necho \$this->cell('Inventory::compact');\n")
    }

    fun `test an inherited action is offered`() {
        cell("Lamp", """
            public function display(): void {}
            public function own(): void {}
        """)
        cell("Sconce", "", parent = "LampCell")
        val result = cellCompletions("<caret>")
        assertContainsElements(result, "Sconce", "Sconce::own")
    }

    fun `test cell names are not completed for other objects`() {
        configure(template("Movie/artist", """
            ${'$'}obj = new SomeOtherObject();
            echo ${'$'}obj->cell('<caret>');
        """.trimIndent()))
        myFixture.completeBasic()

        val result = myFixture.lookupElementStrings
        if (result != null) {
            assertDoesntContain(result, "Inventory", "Admin/Report")
        }
    }

}
