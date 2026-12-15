package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.view.viewfileindex.ViewFileDataIndexer
import com.daveme.chocolateCakePHP.view.viewvariableindex.ViewVariableASTDataIndexer
import com.daveme.chocolateCakePHP.view.viewvariableindex.elementDataKey
import com.intellij.util.indexing.FileContentImpl

class ElementReferenceIndexingTest : Cake5BaseTestCase() {

    override fun setUpTestFiles() {
    }

    fun `test element calls are indexed without an element directory`() {
        val caller = template("Movie/caller", """
            echo ${'$'}this->element('nav', ['x' => ${'$'}y]);
        """.trimIndent()).virtualFile
        assertNull(caller.parent.parent.findChild("element"))

        val content = FileContentImpl.createByFile(caller, project)
        assertTrue(ViewFileDataIndexer.map(content).containsKey("element/nav"))
        assertTrue(ViewVariableASTDataIndexer.map(content).containsKey(elementDataKey("element/nav")))
    }

    fun `test an interpolated element name is not indexed`() {
        val caller = template("Movie/caller", """
            echo ${'$'}this->element("cards/${'$'}type", ['x' => ${'$'}y]);
        """.trimIndent()).virtualFile

        val content = FileContentImpl.createByFile(caller, project)
        assertFalse(ViewFileDataIndexer.map(content).keys.any { it.startsWith("element/cards") })
        assertFalse(ViewVariableASTDataIndexer.map(content).keys.any { it.contains("element/cards") })
    }
}
