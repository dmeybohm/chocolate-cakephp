package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.core.CakeIcons
import com.daveme.chocolateCakePHP.view.CellCallLineMarker
import com.daveme.chocolateCakePHP.view.CreateViewFileAction
import com.daveme.chocolateCakePHP.view.NavigateToViewPopupHandler
import com.daveme.chocolateCakePHP.view.ViewFileLineMarker
import com.daveme.chocolateCakePHP.view.createViewActionPopupFromLocations
import com.intellij.codeInsight.daemon.LineMarkerInfo
import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.openapi.command.undo.UndoManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.ui.TestDialogManager
import com.intellij.openapi.ui.TestInputDialog
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.TestActionEvent
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.Variable

class CellCallLineMarkerTest : Cake3BaseTestCase() {

    private val pluginTemplates = "cake3/vendor/test/test_plugin/src/Template"

    override fun setUpTestFiles() {
        // The index names a cell class's template directory by what it finds when it runs:
        template("Movie/index")
        myFixture.configureByFiles(
            "cake3/src/Controller/AppController.php",
            "cake3/src/View/AppView.php",
            "cake3/src/View/Cell/InventoryCell.php",
            "cake3/vendor/test/test_plugin/src/View/Cell/WidgetCell.php",
            "cake3/vendor/test/test_plugin/src/Template/Cell/Widget/display.ctp",
        )
    }

    private fun thisOfCell(file: PsiFile): PsiElement {
        val call = PsiTreeUtil.findChildrenOfType(file, MethodReference::class.java).first { it.name == "cell" }
        return (call.classReference as Variable).firstChild
    }

    private fun markers(file: PsiFile): List<LineMarkerInfo<*>> =
        calculateLineMarkers(thisOfCell(file), CellCallLineMarker::class)

    private fun marker(file: PsiFile): LineMarkerInfo<*> =
        markers(file).single()

    fun `test a cell call gets no view file marker`() {
        val file = template("Movie/index", "echo \$this->cell('Inventory');")
        assertEmpty(calculateLineMarkers(thisOfCell(file), ViewFileLineMarker::class))
        assertEquals(1, markers(file).size)
    }

    fun `test an element call gets no cell marker`() {
        val file = template("Movie/index", "echo \$this->element('card');")
        assertEmpty(calculateLineMarkers(thisOf(file, "element"), CellCallLineMarker::class))
        assertEquals(1, calculateLineMarkers(thisOf(file, "element"), ViewFileLineMarker::class).size)
    }

    fun `test a cell without an action targets its display template`() {
        template("Cell/Inventory/display")
        val marker = marker(template("Movie/index", "echo \$this->cell('Inventory');"))
        assertEquals(CakeIcons.LOGO_PNG.toString(), marker.icon.toString())
        assertEquals(listOf("src/Template/Cell/Inventory/display.ctp"), markerTargets(marker))
    }

    fun `test a cell action targets the action's template`() {
        template("Cell/Inventory/compact")
        val marker = marker(template("Movie/index", "echo \$this->cell('Inventory::compact');"))
        assertEquals(listOf("src/Template/Cell/Inventory/compact.ctp"), markerTargets(marker))
    }

    fun `test a camel case action targets the underscored template`() {
        template("Cell/Inventory/show_all")
        val marker = marker(template("Movie/index", "echo \$this->cell('Inventory::showAll');"))
        assertEquals(listOf("src/Template/Cell/Inventory/show_all.ctp"), markerTargets(marker))
    }

    fun `test a chained render targets the rendered template`() {
        template("Cell/Inventory/display")
        template("Cell/Inventory/compact")
        val marker = marker(template("Movie/index", "echo \$this->cell('Inventory')->render('compact');"))
        assertEquals(listOf("src/Template/Cell/Inventory/compact.ctp"), markerTargets(marker))
    }

    fun `test render on the variable a cell is assigned to targets the rendered template`() {
        template("Cell/Inventory/display")
        template("Cell/Inventory/compact")
        val marker = marker(template("Movie/index", "\$cell = \$this->cell('Inventory');\necho \$cell->render('compact');"))
        assertEquals(listOf("src/Template/Cell/Inventory/compact.ctp"), markerTargets(marker))
    }

    fun `test a variable also used another way adds the action's template`() {
        template("Cell/Inventory/display")
        template("Cell/Inventory/compact")
        val marker = marker(template("Movie/index", "\$cell = \$this->cell('Inventory');\necho \$cell->render('compact');\necho \$cell;"))
        assertEquals(
            listOf("src/Template/Cell/Inventory/compact.ctp", "src/Template/Cell/Inventory/display.ctp"),
            markerTargets(marker)
        )
    }

    fun `test a nested cell targets the template under its path`() {
        template("Cell/Admin/Report/display")
        val marker = marker(template("Movie/index", "echo \$this->cell('Admin/Report');"))
        assertEquals(listOf("src/Template/Cell/Admin/Report/display.ctp"), markerTargets(marker))
    }

    fun `test a plugin cell targets the plugin's template`() {
        val marker = marker(template("Movie/index", "echo \$this->cell('TestPlugin.Widget');"))
        assertEquals(listOf("vendor/test/test_plugin/src/Template/Cell/Widget/display.ctp"), markerTargets(marker))
    }

    fun `test a plugin cell targets the app's override ahead of the plugin's template`() {
        template("Plugin/TestPlugin/Cell/Widget/display")
        val marker = marker(template("Movie/index", "echo \$this->cell('TestPlugin.Widget');"))
        assertEquals(
            listOf(
                "src/Template/Plugin/TestPlugin/Cell/Widget/display.ctp",
                "vendor/test/test_plugin/src/Template/Cell/Widget/display.ctp",
            ),
            markerTargets(marker)
        )
    }

    fun `test a plugin cell falls back to the app's template`() {
        template("Cell/Widget/summary")
        val marker = marker(template("Movie/index", "echo \$this->cell('TestPlugin.Widget::summary');"))
        assertEquals(listOf("src/Template/Cell/Widget/summary.ctp"), markerTargets(marker))
    }

    fun `test a missing plugin cell template offers the plugin's path and then the app's`() {
        val marker = marker(template("Movie/index", "echo \$this->cell('TestPlugin.Widget::summary');"))
        assertEquals(AllIcons.Actions.AddFile.toString(), marker.icon.toString())
        assertEquals(
            listOf(
                "cake3/vendor/test/test_plugin/src/Template/Cell/Widget/summary.ctp" to
                    "vendor/test/test_plugin/src/Template/Cell/Widget/summary.ctp",
                "cake3/src/Template/Cell/Widget/summary.ctp" to "src/Template/Cell/Widget/summary.ctp",
            ),
            labelledCreates(marker)
        )
    }

    // One of the other plugins may be the theme:
    fun `test an app cell targets a plugin's template at its path when nothing else has it`() {
        template("Cell/Inventory/display", directory = pluginTemplates)
        val marker = marker(template("Movie/index", "echo \$this->cell('Inventory');"))
        assertEquals(1, markerTargets(marker).size)
    }

    fun `test an app cell does not target a plugin's template beside the app's`() {
        template("Cell/Inventory/display", directory = pluginTemplates)
        template("Cell/Inventory/display")
        val marker = marker(template("Movie/index", "echo \$this->cell('Inventory');"))
        assertEquals(1, markerTargets(marker).size)
    }

    fun `test a missing app cell template offers the app's path`() {
        val marker = marker(template("Movie/index", "echo \$this->cell('Inventory');"))
        assertEquals(AllIcons.Actions.AddFile.toString(), marker.icon.toString())
        assertEquals(
            listOf("Cell/Inventory/display.ctp" to "src/Template/Cell/Inventory/display.ctp"),
            labelledCreates(marker)
        )
    }

    fun `test an unknown plugin prefix gets no marker`() {
        assertEmpty(markers(template("Movie/index", "echo \$this->cell('UnknownPlugin.Widget');")))
    }

    fun `test a cell name that is not a literal gets no marker`() {
        assertEmpty(markers(template("Movie/index", "echo \$this->cell(\$name);")))
    }

    private val choosesAction = """
        public function chooses(): void
        {
            ${'$'}this->viewBuilder()->setTemplate('chosen');
        }
    """

    fun `test an action's setTemplate template comes ahead of its default template`() {
        cell("Lamp", choosesAction, parent = "Cell", uses = listOf("Cake\\View\\Cell"))
        template("Cell/Lamp/chosen")
        template("Cell/Lamp/chooses")
        val marker = marker(template("Movie/index", "echo \$this->cell('Lamp::chooses');"))
        assertEquals(
            listOf("src/Template/Cell/Lamp/chosen.ctp", "src/Template/Cell/Lamp/chooses.ctp"),
            markerTargets(marker)
        )
    }

    fun `test a missing setTemplate template is offered ahead of the default template`() {
        cell("Lamp", choosesAction, parent = "Cell", uses = listOf("Cake\\View\\Cell"))
        val marker = marker(template("Movie/index", "echo \$this->cell('Lamp::chooses');"))
        assertEquals(
            listOf(
                "Cell/Lamp/chosen.ctp" to "src/Template/Cell/Lamp/chosen.ctp",
                "Cell/Lamp/chooses.ctp" to "src/Template/Cell/Lamp/chooses.ctp",
            ),
            labelledCreates(marker)
        )
    }

    fun `test a chained render wins over the action's setTemplate`() {
        cell("Lamp", choosesAction, parent = "Cell", uses = listOf("Cake\\View\\Cell"))
        template("Cell/Lamp/chosen")
        template("Cell/Lamp/explicit")
        val marker = marker(template("Movie/index", "echo \$this->cell('Lamp::chooses')->render('explicit');"))
        assertEquals(listOf("src/Template/Cell/Lamp/explicit.ctp"), markerTargets(marker))
    }

    fun `test setTemplatePath in an action adds the template under it to the cell's own`() {
        cell("Lamp", """
            public function moved(): void
            {
                ${'$'}this->viewBuilder()->setTemplatePath('Gadgets');
                ${'$'}this->viewBuilder()->setTemplate('moved_cell');
            }
        """, parent = "Cell", uses = listOf("Cake\\View\\Cell"))
        template("Gadgets/moved_cell")
        template("Cell/Lamp/moved_cell")
        val marker = marker(template("Movie/index", "echo \$this->cell('Lamp::moved');"))
        assertEquals(
            listOf("src/Template/Gadgets/moved_cell.ctp", "src/Template/Cell/Lamp/moved_cell.ctp"),
            markerTargets(marker)
        )
    }

    fun `test setTemplatePath alone in an action moves the action's template`() {
        cell("Lamp", """
            public function pathOnly(): void
            {
                ${'$'}this->viewBuilder()->setTemplatePath('Gadgets');
            }
        """, parent = "Cell", uses = listOf("Cake\\View\\Cell"))
        template("Gadgets/path_only")
        template("Cell/Lamp/path_only")
        val marker = marker(template("Movie/index", "echo \$this->cell('Lamp::pathOnly');"))
        assertEquals(
            listOf("src/Template/Gadgets/path_only.ctp", "src/Template/Cell/Lamp/path_only.ctp"),
            markerTargets(marker)
        )
    }

    fun `test setTemplatePath after setTemplate in an action applies to it`() {
        cell("Lamp", """
            public function moved(): void
            {
                ${'$'}this->viewBuilder()->setTemplate('moved_cell');
                ${'$'}this->viewBuilder()->setTemplatePath('Gadgets');
            }
        """, parent = "Cell", uses = listOf("Cake\\View\\Cell"))
        template("Gadgets/moved_cell")
        template("Cell/Lamp/moved_cell")
        val marker = marker(template("Movie/index", "echo \$this->cell('Lamp::moved');"))
        assertEquals(
            listOf("src/Template/Gadgets/moved_cell.ctp", "src/Template/Cell/Lamp/moved_cell.ctp"),
            markerTargets(marker)
        )
    }

    fun `test setTemplatePath with a setTemplate in a branch keeps the action's template under it`() {
        cell("Lamp", """
            public function pathConditional(): void
            {
                ${'$'}this->viewBuilder()->setTemplatePath('Gadgets');
                if (${'$'}this->request->getQuery('moved')) {
                    ${'$'}this->viewBuilder()->setTemplate('moved_cell');
                }
            }
        """, parent = "Cell", uses = listOf("Cake\\View\\Cell"))
        template("Gadgets/moved_cell")
        template("Gadgets/path_conditional")
        template("Cell/Lamp/moved_cell")
        val marker = marker(template("Movie/index", "echo \$this->cell('Lamp::pathConditional');"))
        assertEquals(
            listOf(
                "src/Template/Gadgets/moved_cell.ctp",
                "src/Template/Cell/Lamp/moved_cell.ctp",
                "src/Template/Gadgets/path_conditional.ctp",
            ),
            markerTargets(marker)
        )
    }

    fun `test setTemplate in another method is not attributed to the action`() {
        cell("Lamp", """
            public function initialize(): void
            {
                ${'$'}this->viewBuilder()->setTemplate('chosen');
            }

            public function display(): void
            {
            }
        """, parent = "Cell", uses = listOf("Cake\\View\\Cell"))
        template("Cell/Lamp/chosen")
        template("Cell/Lamp/display")
        val marker = marker(template("Movie/index", "echo \$this->cell('Lamp');"))
        assertEquals(listOf("src/Template/Cell/Lamp/display.ctp"), markerTargets(marker))
    }

    fun `test a cell call outside a view file gets no marker`() {
        val file = writeFile("cake3/src/View/OtherView.php", """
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
        template("Cell/Inventory/display")
        assertEmpty(markers(file))
    }

    private fun createActions(marker: LineMarkerInfo<*>) =
        (marker.navigationHandler as NavigateToViewPopupHandler).createActions

    fun `test a missing cell class offers to create the cell`() {
        val marker = marker(template("Movie/index", "echo \$this->cell('Gadget');"))
        assertEquals(listOf("Create Cell..."), createActions(marker).map { it.templatePresentation.text })
    }

    fun `test an existing cell class does not offer to create the cell`() {
        val marker = marker(template("Movie/index", "echo \$this->cell('Inventory');"))
        assertEmpty(createActions(marker))
    }

    fun `test the create cell action creates the class`() {
        val marker = marker(template("Movie/index", "echo \$this->cell('Gadget');"))
        val action = createActions(marker).single()
        action.actionPerformed(TestActionEvent.createTestEvent(action))
        assertNotNull(myFixture.findFileInTempDir("cake3/src/View/Cell/GadgetCell.php"))
        assertNotNull(myFixture.findFileInTempDir("cake3/src/Template/Cell/Gadget/display.ctp"))
    }

    fun `test a cell whose action is not an identifier does not offer to create the cell`() {
        val marker = marker(template("Movie/index", "echo \$this->cell('Gadget::show-all');"))
        assertEmpty(createActions(marker))
    }

    private fun perform(action: AnAction) {
        action.actionPerformed(TestActionEvent.createTestEvent(action, SimpleDataContext.getProjectContext(project)))
    }

    private fun isShown(action: AnAction): Boolean {
        val event = TestActionEvent.createTestEvent(action, SimpleDataContext.getProjectContext(project))
        action.update(event)
        return event.presentation.isEnabledAndVisible
    }

    // The create view file entries of the marker's popup:
    private fun createViewFileActions(marker: LineMarkerInfo<*>): List<CreateViewFileAction> {
        val handler = marker.navigationHandler as NavigateToViewPopupHandler
        return createViewActionPopupFromLocations(handler.locations, handler.useAltLabel, handler.onViewFileCreated)
            .childActionsOrStubs
            .filterIsInstance<CreateViewFileAction>()
    }

    private val lampPath = "cake3/src/View/Cell/LampCell.php"

    private val lampDisplay = """
        public function display()
        {
        }
    """

    // The open file's name, and the line above the caret:
    private fun openedAt(): Pair<String, String> {
        val editor = FileEditorManager.getInstance(project).selectedTextEditor!!
        val caretLine = editor.document.getLineNumber(editor.caretModel.offset)
        return editor.virtualFile.name to editor.document.text.lines()[caretLine - 1].trim()
    }

    fun `test create cell is not offered once the class exists for a marker built before it did`() {
        val marker = marker(template("Movie/index", "echo \$this->cell('Gadget');"))
        val action = createActions(marker).single()
        assertTrue(isShown(action))
        writeFile("cake3/src/View/Cell/GadgetCell.php", """
            <?php
            namespace App\View\Cell;

            class GadgetCell extends \Cake\View\Cell
            {
            }
        """.trimIndent())
        assertFalse(isShown(action))
    }

    fun `test creating the template of a missing action adds the method and opens it`() {
        writeFile(lampPath, """
            <?php
            namespace App\View\Cell;

            use Cake\View\Cell;

            class LampCell extends Cell
            {
                public function display()
                {
                }
            }
        """.trimIndent())
        val marker = marker(template("Movie/index", "echo \$this->cell('Lamp::summary');"))
        perform(createViewFileActions(marker).first())
        assertEquals("<?php", textOf("cake3/src/Template/Cell/Lamp/summary.ctp"))
        assertEquals(
            """
            <?php
            namespace App\View\Cell;

            use Cake\View\Cell;

            class LampCell extends Cell
            {
                public function display()
                {
                }

                public function summary()
                {
                }
            }
            """.trimIndent(),
            textOf(lampPath)
        )
        assertEquals("LampCell.php" to "public function summary()", openedAt())
    }

    fun `test the added method has a parameter for each data key`() {
        cell("Lamp", lampDisplay, parent = "Cell", uses = listOf("Cake\\View\\Cell"))
        val marker = marker(template("Movie/index", "echo \$this->cell('Lamp::summary', ['id' => 42, 'title' => 'x']);"))
        perform(createViewFileActions(marker).first())
        assertTrue(textOf(lampPath)!!.contains("public function summary(\$id, \$title)"))
    }

    fun `test one undo removes both the template and the method`() {
        cell("Lamp", lampDisplay, parent = "Cell", uses = listOf("Cake\\View\\Cell"))
        val marker = marker(template("Movie/index", "echo \$this->cell('Lamp::summary');"))
        perform(createViewFileActions(marker).first())
        val fileEditor = FileEditorManager.getInstance(project).selectedEditor!!
        UndoManager.getInstance(project).undo(fileEditor)
        assertFalse(textOf(lampPath)!!.contains("summary"))
        assertNull(myFixture.findFileInTempDir("cake3/src/Template/Cell/Lamp/summary.ctp"))
    }

    fun `test a bare name without display adds display`() {
        cell("Lamp", "", parent = "Cell", uses = listOf("Cake\\View\\Cell"))
        val marker = marker(template("Movie/index", "echo \$this->cell('Lamp');"))
        perform(createViewFileActions(marker).first())
        assertEquals("LampCell.php" to "public function display()", openedAt())
    }

    fun `test an existing action adds no method and opens the template`() {
        val before = textOf("cake3/src/View/Cell/InventoryCell.php")
        val marker = marker(template("Movie/index", "echo \$this->cell('Inventory::compact');"))
        perform(createViewFileActions(marker).first())
        assertEquals(before, textOf("cake3/src/View/Cell/InventoryCell.php"))
        assertEquals("compact.ctp", FileEditorManager.getInstance(project).selectedTextEditor!!.virtualFile.name)
    }

    fun `test an inherited action adds no method`() {
        writeFile("cake3/src/View/Cell/BaseLampCell.php", """
            <?php
            namespace App\View\Cell;

            class BaseLampCell extends \Cake\View\Cell
            {
                public function summary()
                {
                }
            }
        """.trimIndent())
        writeFile(lampPath, """
            <?php
            namespace App\View\Cell;

            class LampCell extends BaseLampCell
            {
            }
        """.trimIndent())
        val marker = marker(template("Movie/index", "echo \$this->cell('Lamp::summary');"))
        perform(createViewFileActions(marker).first())
        assertFalse(textOf(lampPath)!!.contains("summary"))
        assertNotNull(textOf("cake3/src/Template/Cell/Lamp/summary.ctp"))
    }

    fun `test a protected, private or static method of the action's name adds no method`() {
        for (method in listOf("protected function summary()", "private function summary()", "public static function summary()")) {
            cell("Lamp", "$method\n{\n}", parent = "Cell", uses = listOf("Cake\\View\\Cell"))
            val marker = marker(template("Movie/index", "echo \$this->cell('Lamp::summary');"))
            assertEmpty(createActions(marker))
            perform(createViewFileActions(marker).first())
            assertEquals(1, Regex("function summary").findAll(textOf(lampPath)!!).count())
            myFixture.findFileInTempDir("cake3/src/Template/Cell/Lamp/summary.ctp")!!.let { file ->
                com.intellij.openapi.application.WriteAction.run<Exception> { file.delete(this) }
            }
        }
    }

    fun `test an empty action neither offers nor adds a method`() {
        cell("Lamp", "", parent = "Cell", uses = listOf("Cake\\View\\Cell"))
        val marker = marker(template("Movie/index", "echo \$this->cell('Lamp::');"))
        assertEmpty(createActions(marker))
        perform(createViewFileActions(marker).first())
        assertFalse(textOf(lampPath)!!.contains("function"))
    }

    fun `test an action that is not an identifier adds no method`() {
        cell("Lamp", lampDisplay, parent = "Cell", uses = listOf("Cake\\View\\Cell"))
        val marker = marker(template("Movie/index", "echo \$this->cell('Lamp::show-all');"))
        assertEmpty(createActions(marker))
        perform(createViewFileActions(marker).first())
        assertFalse(textOf(lampPath)!!.contains("show"))
    }

    fun `test the custom path entry adds the method`() {
        cell("Lamp", lampDisplay, parent = "Cell", uses = listOf("Cake\\View\\Cell"))
        val marker = marker(template("Movie/index", "echo \$this->cell('Lamp::summary');"))
        val custom = createViewFileActions(marker).single { it.allowEdit }
        val previous = TestDialogManager.setTestInputDialog(TestInputDialog { "cake3/src/Template/Cell/Lamp/other.ctp" })
        try {
            perform(custom)
        } finally {
            TestDialogManager.setTestInputDialog(previous)
        }
        assertNotNull(textOf("cake3/src/Template/Cell/Lamp/other.ctp"))
        assertTrue(textOf(lampPath)!!.contains("public function summary()"))
    }

    fun `test creating the template of a plugin cell's missing action adds the method`() {
        val marker = marker(template("Movie/index", "echo \$this->cell('TestPlugin.Widget::summary');"))
        perform(createViewFileActions(marker).first())
        assertTrue(textOf("cake3/vendor/test/test_plugin/src/View/Cell/WidgetCell.php")!!.contains("public function summary()"))
        assertEquals("WidgetCell.php" to "public function summary()", openedAt())
    }

    fun `test a missing action whose template exists offers to create the action`() {
        cell("Lamp", lampDisplay, parent = "Cell", uses = listOf("Cake\\View\\Cell"))
        template("Cell/Lamp/summary", "echo 'kept';")
        val marker = marker(template("Movie/index", "echo \$this->cell('Lamp::summary');"))
        val action = createActions(marker).single()
        assertEquals("Create Action 'summary'...", action.templatePresentation.text)
        assertTrue(isShown(action))
        perform(action)
        assertTrue(textOf(lampPath)!!.contains("public function summary()"))
        assertEquals("<?php\necho 'kept';", textOf("cake3/src/Template/Cell/Lamp/summary.ctp"))
        assertEquals("LampCell.php" to "public function summary()", openedAt())
        assertFalse(isShown(action))
    }

    fun `test create action is not offered for a missing class`() {
        assertEquals(
            listOf("Create Cell..."),
            createActions(marker(template("Movie/index", "echo \$this->cell('Gadget::summary');"))).map { it.templatePresentation.text }
        )
    }

    fun `test create action is not offered for an existing action`() {
        assertEmpty(createActions(marker(template("Movie/index", "echo \$this->cell('Inventory::compact');"))))
    }

    fun `test an interpolated cell name gets no marker`() {
        assertEmpty(markers(template("Movie/index", "echo \$this->cell(\"Inventory\$x\");")))
    }

    fun `test a chained render with an interpolated name targets the action's template`() {
        template("Cell/Inventory/display")
        template("Cell/Inventory/compact")
        val marker = marker(template("Movie/index", "echo \$this->cell('Inventory')->render(\"compact_\$x\");"))
        assertEquals(listOf("src/Template/Cell/Inventory/display.ctp"), markerTargets(marker))
    }
}
