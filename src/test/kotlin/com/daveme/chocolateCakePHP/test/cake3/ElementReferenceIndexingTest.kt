package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.view.viewfileindex.ViewFileDataIndexer
import com.daveme.chocolateCakePHP.view.viewvariableindex.ViewVariableASTDataIndexer
import com.daveme.chocolateCakePHP.view.viewvariableindex.elementDataKey
import com.intellij.util.indexing.FileContentImpl

class ElementReferenceIndexingTest : Cake3BaseTestCase() {

    override fun setUpTestFiles() {
    }

    fun `test element calls are indexed without an element directory`() {
        val caller = template("Movie/caller", """
            echo ${'$'}this->element('nav', ['x' => ${'$'}y]);
        """.trimIndent()).virtualFile
        assertNull(caller.parent.parent.findChild("Element"))

        val content = FileContentImpl.createByFile(caller, project)
        assertTrue(ViewFileDataIndexer.map(content).containsKey("Element/nav"))
        assertTrue(ViewVariableASTDataIndexer.map(content).containsKey(elementDataKey("Element/nav")))
    }

    fun `test an interpolated element name is not indexed`() {
        val caller = template("Movie/caller", """
            echo ${'$'}this->element("cards/${'$'}type", ['x' => ${'$'}y]);
        """.trimIndent()).virtualFile

        val content = FileContentImpl.createByFile(caller, project)
        assertFalse(ViewFileDataIndexer.map(content).keys.any { it.startsWith("Element/cards") })
        assertFalse(ViewVariableASTDataIndexer.map(content).keys.any { it.contains("Element/cards") })
    }
}
