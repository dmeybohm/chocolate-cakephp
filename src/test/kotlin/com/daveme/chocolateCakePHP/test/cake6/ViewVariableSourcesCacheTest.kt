package com.daveme.chocolateCakePHP.test.cake6

import com.intellij.openapi.command.WriteCommandAction
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiFile

/**
 * The variables of a template follow the edits made to the files they come from.
 */
class ViewVariableSourcesCacheTest : Cake6BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake6/src6/Controller/AppController.php")
    }

    // Changes the text of the file in the editor, without saving it:
    private fun editUnsaved(file: PsiFile, old: String, new: String) {
        val documents = PsiDocumentManager.getInstance(project)
        val document = documents.getDocument(file)!!
        WriteCommandAction.runWriteCommandAction(project) {
            document.setText(document.text.replace(old, new))
            documents.commitDocument(document)
        }
    }

    fun `test a variable of an action is found after the action is edited`() {
        val file = controller("Movie", body = "\$this->set('first', 1);")
        val index = template("Movie/index")
        assertEquals(setOf("first"), viewVariablesOf(index))
        editUnsaved(file, "\$this->set('first', 1);", "echo 'longer';\n\$this->set('first', 1);\n\$this->set('second', 2);")
        assertEquals(setOf("first", "second"), viewVariablesOf(index))
    }

    fun `test a set in a calling template is read after an edit above its render`() {
        controller("Movie", body = "echo 1;")
        val caller = template("Movie/index", "\$this->set('before', 1);\necho \$this->render('other');\n\$this->set('after', 1);")
        val other = template("Movie/other")
        assertEquals(setOf("before"), viewVariablesOf(other))
        editUnsaved(caller, "<?php\n", "<?php\n// A comment that moves everything below it, further than the calls are long, down the file\n")
        assertEquals(setOf("before"), viewVariablesOf(other))
    }

    fun `test a render removed from a calling template no longer gives its variables`() {
        controller("Movie", body = "echo 1;")
        val caller = template("Movie/index", "\$this->set('before', 1);\necho \$this->render('other');")
        val other = template("Movie/other")
        assertEquals(setOf("before"), viewVariablesOf(other))
        editUnsaved(caller, "echo \$this->render('other');", "")
        assertEmpty(viewVariablesOf(other))
    }

    fun `test the data of an element call is read after an edit above it`() {
        controller("Movie", body = "echo 1;")
        val caller = template("Movie/index", "echo \$this->element('box', ['size' => 1]);")
        val box = template("element/box")
        assertEquals(setOf("size"), viewVariablesOf(box))
        editUnsaved(caller, "<?php\n", "<?php\n// Moved\n")
        assertEquals(setOf("size"), viewVariablesOf(box))
    }
    fun `test an undefined variable warning follows an edit to the action`() {
        val file = controller("Movie", body = "\$this->set('colour', 'red');")
        val index = template("Movie/index", "echo \$colour;\necho \$width;")
        assertEquals(listOf("\$width"), undefinedVariables(index))
        editUnsaved(file, "'colour'", "'width'")
        assertEquals(listOf("\$colour"), undefinedVariables(index))
    }
    fun `test a template that is moved takes the variables of its new action`() {
        controller("Movie", body = "\$this->set('colour', 'red');")
        controller("Lamp", body = "\$this->set('width', 1);")
        val index = template("Movie/index", "echo \$colour;\necho \$width;")
        template("Lamp/other")
        assertEquals(listOf("\$width"), undefinedVariables(index))
        myFixture.moveFile("$templatesDirectory/Movie/index.$templateExtension", "$templatesDirectory/Lamp")
        assertEquals(listOf("\$colour"), undefinedVariables(index))
    }
}
