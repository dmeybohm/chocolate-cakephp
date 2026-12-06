package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.cake.CakeIcons
import com.daveme.chocolateCakePHP.controller.NavigateToViewPopupHandler
import com.daveme.chocolateCakePHP.view.ViewFileLineMarker
import com.intellij.codeInsight.daemon.LineMarkerInfo
import com.intellij.icons.AllIcons
import com.intellij.testFramework.TestActionEvent
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.Variable

class CellCallLineMarkerTest : Cake5BaseTestCase() {

    private val pluginTemplates = "cake5/vendor/test/test_plugin/templates"

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake5/src5/Controller/AppController.php",
            "cake5/src5/View/AppView.php",
            "cake5/src5/View/Cell/InventoryCell.php",
            "cake5/src5/View/Cell/Admin/ReportCell.php",
            "cake5/vendor/test/test_plugin/src/View/Cell/WidgetCell.php",
            "cake5/vendor/test/test_plugin/templates/cell/Widget/display.php",
        )
    }

    private fun thisOfCell(file: PsiFile): PsiElement {
        val call = PsiTreeUtil.findChildrenOfType(file, MethodReference::class.java).first { it.name == "cell" }
        return (call.classReference as Variable).firstChild
    }

    private fun markers(file: PsiFile): List<LineMarkerInfo<*>> =
        calculateLineMarkers(thisOfCell(file), ViewFileLineMarker::class)

    private fun marker(file: PsiFile): LineMarkerInfo<*> =
        markers(file).single()

    private fun targets(marker: LineMarkerInfo<*>): List<String> =
        gotoRelatedItems(marker)
            .mapNotNull { (it.element as? PsiFile)?.virtualFile?.path?.substringAfter("/src/cake5/") }

    // The create popup's entries, as label and path:
    private fun creates(marker: LineMarkerInfo<*>): List<Pair<String, String>> {
        val paths = (marker.navigationHandler as NavigateToViewPopupHandler).allViewPaths
        return (paths.defaultViewPaths + paths.otherViewPaths).map { it.label to it.fullPath.substringAfter("cake5/") }
    }

    private fun movieTemplate(code: String): PsiFile =
        template("Movie/index", code)

    fun `test a cell without an action targets its display template`() {
        template("cell/Inventory/display")
        val marker = marker(movieTemplate("echo \$this->cell('Inventory');"))
        assertEquals(CakeIcons.LOGO_PNG.toString(), marker.icon.toString())
        assertEquals(listOf("templates/cell/Inventory/display.php"), targets(marker))
    }

    fun `test a cell action targets the action's template`() {
        template("cell/Inventory/compact")
        val marker = marker(movieTemplate("echo \$this->cell('Inventory::compact');"))
        assertEquals(listOf("templates/cell/Inventory/compact.php"), targets(marker))
    }

    fun `test a camel case action targets the underscored template`() {
        template("cell/Inventory/show_all")
        val marker = marker(movieTemplate("echo \$this->cell('Inventory::showAll');"))
        assertEquals(listOf("templates/cell/Inventory/show_all.php"), targets(marker))
    }

    fun `test a chained render targets the rendered template`() {
        template("cell/Inventory/display")
        template("cell/Inventory/compact")
        val marker = marker(movieTemplate("echo \$this->cell('Inventory')->render('compact');"))
        assertEquals(listOf("templates/cell/Inventory/compact.php"), targets(marker))
    }

    fun `test render on the variable a cell is assigned to targets the rendered template`() {
        template("cell/Inventory/display")
        template("cell/Inventory/compact")
        val marker = marker(movieTemplate("\$cell = \$this->cell('Inventory');\necho \$cell->render('compact');"))
        assertEquals(listOf("templates/cell/Inventory/compact.php"), targets(marker))
    }

    fun `test a variable also used another way adds the action's template`() {
        template("cell/Inventory/display")
        template("cell/Inventory/compact")
        val marker = marker(movieTemplate("\$cell = \$this->cell('Inventory');\necho \$cell->render('compact');\necho \$cell;"))
        assertEquals(
            listOf("templates/cell/Inventory/compact.php", "templates/cell/Inventory/display.php"),
            targets(marker)
        )
    }

    fun `test a nested cell targets the template under its path`() {
        template("cell/Admin/Report/display")
        val marker = marker(movieTemplate("echo \$this->cell('Admin/Report');"))
        assertEquals(listOf("templates/cell/Admin/Report/display.php"), targets(marker))
    }

    fun `test a plugin cell targets the plugin's template`() {
        val marker = marker(movieTemplate("echo \$this->cell('TestPlugin.Widget');"))
        assertEquals(listOf("vendor/test/test_plugin/templates/cell/Widget/display.php"), targets(marker))
    }

    fun `test a plugin cell targets the app's override ahead of the plugin's template`() {
        template("plugin/TestPlugin/cell/Widget/display")
        val marker = marker(movieTemplate("echo \$this->cell('TestPlugin.Widget');"))
        assertEquals(
            listOf(
                "templates/plugin/TestPlugin/cell/Widget/display.php",
                "vendor/test/test_plugin/templates/cell/Widget/display.php",
            ),
            targets(marker)
        )
    }

    fun `test a plugin cell falls back to the app's template`() {
        template("cell/Widget/summary")
        val marker = marker(movieTemplate("echo \$this->cell('TestPlugin.Widget::summary');"))
        assertEquals(listOf("templates/cell/Widget/summary.php"), targets(marker))
    }

    fun `test a missing plugin cell template offers the plugin's path and then the app's`() {
        val marker = marker(movieTemplate("echo \$this->cell('TestPlugin.Widget::summary');"))
        assertEquals(AllIcons.Actions.AddFile.toString(), marker.icon.toString())
        assertEquals(
            listOf(
                "cake5/vendor/test/test_plugin/templates/cell/Widget/summary.php" to
                    "vendor/test/test_plugin/templates/cell/Widget/summary.php",
                "cake5/templates/cell/Widget/summary.php" to "templates/cell/Widget/summary.php",
            ),
            creates(marker)
        )
    }

    fun `test an app cell does not target a plugin's template at its path`() {
        template("cell/Inventory/display", directory = pluginTemplates)
        val marker = marker(movieTemplate("echo \$this->cell('Inventory');"))
        assertEquals(AllIcons.Actions.AddFile.toString(), marker.icon.toString())
        assertEmpty(targets(marker))
    }

    fun `test a missing app cell template offers the app's path`() {
        val marker = marker(movieTemplate("echo \$this->cell('Inventory');"))
        assertEquals(AllIcons.Actions.AddFile.toString(), marker.icon.toString())
        assertEquals(
            listOf("cell/Inventory/display.php" to "templates/cell/Inventory/display.php"),
            creates(marker)
        )
    }

    fun `test an unknown plugin prefix gets no marker`() {
        assertEmpty(markers(movieTemplate("echo \$this->cell('UnknownPlugin.Widget');")))
    }

    fun `test a cell name that is not a literal gets no marker`() {
        assertEmpty(markers(movieTemplate("echo \$this->cell(\$name);")))
    }

    private fun lampCell(members: String) {
        writeFile("cake5/src5/View/Cell/LampCell.php", """
            <?php
            namespace App\View\Cell;

            use Cake\View\Cell;

            class LampCell extends Cell
            {
            $members
            }
        """.trimIndent())
    }

    private val choosesAction = """
        public function chooses(): void
        {
            ${'$'}this->viewBuilder()->setTemplate('chosen');
        }
    """

    fun `test an action's setTemplate template comes ahead of its default template`() {
        lampCell(choosesAction)
        template("cell/Lamp/chosen")
        template("cell/Lamp/chooses")
        val marker = marker(movieTemplate("echo \$this->cell('Lamp::chooses');"))
        assertEquals(
            listOf("templates/cell/Lamp/chosen.php", "templates/cell/Lamp/chooses.php"),
            targets(marker)
        )
    }

    fun `test a missing setTemplate template is offered ahead of the default template`() {
        lampCell(choosesAction)
        val marker = marker(movieTemplate("echo \$this->cell('Lamp::chooses');"))
        assertEquals(
            listOf(
                "cell/Lamp/chosen.php" to "templates/cell/Lamp/chosen.php",
                "cell/Lamp/chooses.php" to "templates/cell/Lamp/chooses.php",
            ),
            creates(marker)
        )
    }

    fun `test a chained render wins over the action's setTemplate`() {
        lampCell(choosesAction)
        template("cell/Lamp/chosen")
        template("cell/Lamp/explicit")
        val marker = marker(movieTemplate("echo \$this->cell('Lamp::chooses')->render('explicit');"))
        assertEquals(listOf("templates/cell/Lamp/explicit.php"), targets(marker))
    }

    fun `test setTemplatePath in an action adds the template under it to the cell's own`() {
        lampCell("""
            public function moved(): void
            {
                ${'$'}this->viewBuilder()->setTemplatePath('Gadgets');
                ${'$'}this->viewBuilder()->setTemplate('moved_cell');
            }
        """)
        template("Gadgets/moved_cell")
        template("cell/Lamp/moved_cell")
        val marker = marker(movieTemplate("echo \$this->cell('Lamp::moved');"))
        assertEquals(
            listOf("templates/Gadgets/moved_cell.php", "templates/cell/Lamp/moved_cell.php"),
            targets(marker)
        )
    }

    fun `test setTemplatePath alone in an action moves the action's template`() {
        lampCell("""
            public function pathOnly(): void
            {
                ${'$'}this->viewBuilder()->setTemplatePath('Gadgets');
            }
        """)
        template("Gadgets/path_only")
        template("cell/Lamp/path_only")
        val marker = marker(movieTemplate("echo \$this->cell('Lamp::pathOnly');"))
        assertEquals(
            listOf("templates/Gadgets/path_only.php", "templates/cell/Lamp/path_only.php"),
            targets(marker)
        )
    }

    fun `test setTemplatePath after setTemplate in an action applies to it`() {
        lampCell("""
            public function moved(): void
            {
                ${'$'}this->viewBuilder()->setTemplate('moved_cell');
                ${'$'}this->viewBuilder()->setTemplatePath('Gadgets');
            }
        """)
        template("Gadgets/moved_cell")
        template("cell/Lamp/moved_cell")
        val marker = marker(movieTemplate("echo \$this->cell('Lamp::moved');"))
        assertEquals(
            listOf("templates/Gadgets/moved_cell.php", "templates/cell/Lamp/moved_cell.php"),
            targets(marker)
        )
    }

    fun `test setTemplatePath with a setTemplate in a branch keeps the action's template under it`() {
        lampCell("""
            public function pathConditional(): void
            {
                ${'$'}this->viewBuilder()->setTemplatePath('Gadgets');
                if (${'$'}this->request->getQuery('moved')) {
                    ${'$'}this->viewBuilder()->setTemplate('moved_cell');
                }
            }
        """)
        template("Gadgets/moved_cell")
        template("Gadgets/path_conditional")
        template("cell/Lamp/moved_cell")
        val marker = marker(movieTemplate("echo \$this->cell('Lamp::pathConditional');"))
        assertEquals(
            listOf(
                "templates/Gadgets/moved_cell.php",
                "templates/cell/Lamp/moved_cell.php",
                "templates/Gadgets/path_conditional.php",
            ),
            targets(marker)
        )
    }

    fun `test setTemplate in another method is not attributed to the action`() {
        lampCell("""
            public function initialize(): void
            {
                ${'$'}this->viewBuilder()->setTemplate('chosen');
            }

            public function display(): void
            {
            }
        """)
        template("cell/Lamp/chosen")
        template("cell/Lamp/display")
        val marker = marker(movieTemplate("echo \$this->cell('Lamp');"))
        assertEquals(listOf("templates/cell/Lamp/display.php"), targets(marker))
    }

    fun `test a cell call outside a view file gets no marker`() {
        val file = writeFile("cake5/src5/View/OtherView.php", """
            <?php
            namespace App\View;

            class OtherView extends AppView
            {
                public function sidebar()
                {
                    return ${'$'}this->cell('Inventory');
                }
            }
        """.trimIndent())
        template("cell/Inventory/display")
        assertEmpty(markers(file))
    }

    private fun createActions(marker: LineMarkerInfo<*>) =
        (marker.navigationHandler as NavigateToViewPopupHandler).createActions

    fun `test a missing cell class offers to create the cell`() {
        val marker = marker(movieTemplate("echo \$this->cell('Gadget');"))
        assertEquals(listOf("Create Cell..."), createActions(marker).map { it.templatePresentation.text })
    }

    fun `test an existing cell class does not offer to create the cell`() {
        val marker = marker(movieTemplate("echo \$this->cell('Inventory');"))
        assertEmpty(createActions(marker))
    }

    fun `test the create cell action creates the class`() {
        val marker = marker(movieTemplate("echo \$this->cell('Gadget');"))
        val action = createActions(marker).single()
        action.actionPerformed(TestActionEvent.createTestEvent(action))
        assertNotNull(myFixture.findFileInTempDir("cake5/src5/View/Cell/GadgetCell.php"))
        assertNotNull(myFixture.findFileInTempDir("cake5/templates/cell/Gadget/display.php"))
    }

    fun `test a cell whose action is not an identifier does not offer to create the cell`() {
        val marker = marker(movieTemplate("echo \$this->cell('Gadget::show-all');"))
        assertEmpty(createActions(marker))
    }
}

