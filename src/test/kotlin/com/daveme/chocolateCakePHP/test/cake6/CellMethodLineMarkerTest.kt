package com.daveme.chocolateCakePHP.test.cake6

import com.daveme.chocolateCakePHP.controller.ControllerMethodLineMarker
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.Variable

class CellMethodLineMarkerTest : Cake6BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake6/src6/Controller/AppController.php",
            "cake6/src6/View/AppView.php",
            "cake6/templates/cell/Inventory/display.php",
            "cake6/templates/cell/Inventory/compact.php",
            "cake6/templates/cell/Admin/Report/display.php",
            "cake6/vendor/test/test_plugin/templates/cell/Widget/display.php",
        )
    }

    private fun targetPaths(element: com.intellij.psi.PsiElement): Set<String> {
        val markers = calculateLineMarkers(element, ControllerMethodLineMarker::class)
        assertEquals(1, markers.size)
        return gotoRelatedItems(markers.first())
            .mapNotNull { (it.element as? PsiFile)?.virtualFile?.path?.substringAfter("/cake6/") }
            .toSet()
    }

    private fun method(name: String): Method =
        PsiTreeUtil.findChildrenOfType(myFixture.file, Method::class.java).first { it.name == name }

    private fun thisOfCall(methodName: String): Variable {
        val ref = PsiTreeUtil.findChildrenOfType(myFixture.file, MethodReference::class.java)
            .first { it.name == methodName }
        var receiver: com.intellij.psi.PsiElement? = ref
        while (receiver is MethodReference) {
            receiver = receiver.classReference
        }
        return receiver as Variable
    }

    fun `test marker on a cell action targets its template`() {
        configure(writeFile("cake6/src6/View/Cell/InventoryCell.php", """
        <?php
        namespace App\View\Cell;

        use Cake\View\Cell;

        class InventoryCell extends Cell
        {
            public function display(): void {}
        }
        """.trimIndent()))
        assertEquals(
            setOf("templates/cell/Inventory/display.php"),
            targetPaths(method("display").nameIdentifier!!)
        )
    }

    fun `test marker on a sub-namespace cell action targets its template`() {
        configure(writeFile("cake6/src6/View/Cell/Admin/ReportCell.php", """
        <?php
        namespace App\View\Cell\Admin;

        use Cake\View\Cell;

        class ReportCell extends Cell
        {
            public function display(): void {}
        }
        """.trimIndent()))
        assertEquals(
            setOf("templates/cell/Admin/Report/display.php"),
            targetPaths(method("display").nameIdentifier!!)
        )
    }

    fun `test setTemplate in a cell action gets its own marker`() {
        configure(writeFile("cake6/src6/View/Cell/InventoryCell.php", """
        <?php
        namespace App\View\Cell;

        use Cake\View\Cell;

        class InventoryCell extends Cell
        {
            public function display(): void {
                ${'$'}this->viewBuilder()->setTemplate('compact');
            }
        }
        """.trimIndent()))
        assertEquals(
            setOf("templates/cell/Inventory/compact.php"),
            targetPaths(thisOfCall("setTemplate").firstChild)
        )
        assertEquals(
            setOf("templates/cell/Inventory/display.php", "templates/cell/Inventory/compact.php"),
            targetPaths(method("display").nameIdentifier!!)
        )
    }

    fun `test setTemplatePath chain in a cell action marks the chained template both places`() {
        configure(writeFile("cake6/src6/View/Cell/InventoryCell.php", """
        <?php
        namespace App\View\Cell;

        use Cake\View\Cell;

        class InventoryCell extends Cell
        {
            public function display(): void {
                ${'$'}this->viewBuilder()->setTemplatePath('cell/Admin/Report')->setTemplate('display');
            }
        }
        """.trimIndent()))
        assertEquals(
            setOf("templates/cell/Admin/Report/display.php", "templates/cell/Inventory/display.php"),
            targetPaths(thisOfCall("setTemplate").firstChild)
        )
    }

    fun `test setTemplatePath alone in a cell action marks the action's template under it`() {
        template("Gadgets/compact")
        configure(writeFile("cake6/src6/View/Cell/InventoryCell.php", """
        <?php
        namespace App\View\Cell;

        use Cake\View\Cell;

        class InventoryCell extends Cell
        {
            public function compact(): void {
                ${'$'}this->viewBuilder()->setTemplatePath('Gadgets');
            }
        }
        """.trimIndent()))
        assertEquals(
            setOf("templates/cell/Inventory/compact.php", "templates/Gadgets/compact.php"),
            targetPaths(method("compact").nameIdentifier!!)
        )
    }

    fun `test missing cell template offers to create it under the cell directory`() {
        configure(writeFile("cake6/src6/View/Cell/InventoryCell.php", """
        <?php
        namespace App\View\Cell;

        use Cake\View\Cell;

        class InventoryCell extends Cell
        {
            public function bigList(): void {}
        }
        """.trimIndent()))
        val markers = calculateLineMarkers(method("bigList").nameIdentifier!!, ControllerMethodLineMarker::class)
        assertEquals(1, markers.size)
        assertEmpty(gotoRelatedItems(markers.first()))
        val handler = markers.first().navigationHandler as com.daveme.chocolateCakePHP.view.navigation.NavigateToViewPopupHandler
        val fullPath = handler.allViewPaths.defaultViewPath.fullPath
        assertTrue(fullPath, fullPath.endsWith("templates/cell/Inventory/big_list.php"))
        assertEmpty(handler.allViewPaths.dataViewPaths)
    }

    fun `test marker on a plugin cell action targets the plugin's template`() {
        configure(writeFile("cake6/vendor/test/test_plugin/src/View/Cell/WidgetCell.php", """
        <?php
        namespace TestPlugin\View\Cell;

        use Cake\View\Cell;

        class WidgetCell extends Cell
        {
            public function display(): void {}
        }
        """.trimIndent()))
        assertEquals(
            setOf("vendor/test/test_plugin/templates/cell/Widget/display.php"),
            targetPaths(method("display").nameIdentifier!!)
        )
    }

}
