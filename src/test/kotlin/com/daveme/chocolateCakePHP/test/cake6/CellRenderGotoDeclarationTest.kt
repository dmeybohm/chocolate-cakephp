package com.daveme.chocolateCakePHP.test.cake6

import com.daveme.chocolateCakePHP.view.CellGotoDeclarationHandler
import com.intellij.psi.PsiFile

class CellRenderGotoDeclarationTest : Cake6BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake6/src6/Controller/AppController.php",
            "cake6/src6/View/AppView.php",
            "cake6/src6/View/Cell/InventoryCell.php",
            "cake6/src6/View/Cell/Admin/ReportCell.php",
            "cake6/templates/Movie/artist.php",
            "cake6/templates/cell/Inventory/display.php",
            "cake6/templates/cell/Inventory/compact.php",
            "cake6/templates/cell/Admin/Report/display.php",
            "cake6/vendor/test/test_plugin/src/View/Cell/WidgetCell.php",
            "cake6/vendor/test/test_plugin/templates/cell/Widget/display.php",
        )
    }

    private fun targetPaths(): List<String> =
        gotoDeclarationHandlerTargets(CellGotoDeclarationHandler())
            ?.mapNotNull { (it as? PsiFile)?.virtualFile?.path?.substringAfter("/cake6/") }
            ?: emptyList()

    fun `test chained render goes to the cell template`() {
        configure(template("Movie/artist", """
        echo ${'$'}this->cell('Inventory')->render('<caret>compact');
        """.trimIndent()))
        assertEquals(listOf("templates/cell/Inventory/compact.php"), targetPaths())
    }

    fun `test render on a variable assigned a cell goes to the cell template`() {
        configure(template("Movie/artist", """
        ${'$'}cell = ${'$'}this->cell('Inventory');
        echo ${'$'}cell->render('<caret>compact');
        """.trimIndent()))
        assertEquals(listOf("templates/cell/Inventory/compact.php"), targetPaths())
    }

    fun `test render on a sub-namespace cell goes to its template`() {
        configure(template("Movie/artist", """
        echo ${'$'}this->cell('Admin/Report')->render('<caret>display');
        """.trimIndent()))
        assertEquals(listOf("templates/cell/Admin/Report/display.php"), targetPaths())
    }

    fun `test render on an unrelated receiver does not navigate`() {
        configure(template("Movie/artist", """
        ${'$'}cell = new SomeOtherObject();
        echo ${'$'}cell->render('<caret>compact');
        """.trimIndent()))
        assertEmpty(targetPaths())
    }

    fun `test render on a cell call of another object does not navigate`() {
        configure(template("Movie/artist", """
        ${'$'}obj = new SomeOtherObject();
        echo ${'$'}obj->cell('Inventory')->render('<caret>compact');
        """.trimIndent()))
        assertEmpty(targetPaths())
    }

    fun `test render on a plugin cell goes to the plugin's cell template`() {
        configure(template("Movie/artist", """
        echo ${'$'}this->cell('TestPlugin.Widget')->render('<caret>display');
        """.trimIndent()))
        assertEquals(listOf("vendor/test/test_plugin/templates/cell/Widget/display.php"), targetPaths())
    }

    fun `test render on a plugin cell goes to the app's override ahead of the plugin's template`() {
        template("plugin/TestPlugin/cell/Widget/display")
        configure(template("Movie/artist", """
        echo ${'$'}this->cell('TestPlugin.Widget')->render('<caret>display');
        """.trimIndent()))
        assertEquals(
            listOf(
                "templates/plugin/TestPlugin/cell/Widget/display.php",
                "vendor/test/test_plugin/templates/cell/Widget/display.php",
            ),
            targetPaths()
        )
    }

    fun `test render on a plugin cell falls back to the app's template`() {
        template("cell/Widget/summary")
        configure(template("Movie/artist", """
        echo ${'$'}this->cell('TestPlugin.Widget')->render('<caret>summary');
        """.trimIndent()))
        assertEquals(listOf("templates/cell/Widget/summary.php"), targetPaths())
    }

    // One of the other plugins may be the theme:
    fun `test render on an app cell goes to a plugin's template at its path when nothing else has it`() {
        template("cell/Inventory/summary", directory = "cake6/vendor/test/test_plugin/templates")
        configure(template("Movie/artist", """
        echo ${'$'}this->cell('Inventory')->render('<caret>summary');
        """.trimIndent()))
        assertEquals(listOf("vendor/test/test_plugin/templates/cell/Inventory/summary.php"), targetPaths())
    }

    fun `test an interpolated chained render gives no targets`() {
        configure(template("Movie/artist", """
        echo ${'$'}this->cell('Inventory')->render("com<caret>pact_${'$'}x");
        """.trimIndent()))
        assertEquals(emptyList<String>(), targetPaths())
    }
}
