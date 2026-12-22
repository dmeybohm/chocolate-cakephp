package com.daveme.chocolateCakePHP.test.core

import com.daveme.chocolateCakePHP.test.BaseTestCase
import com.daveme.chocolateCakePHP.ui.EditEntryDialog
import java.util.function.Consumer
import javax.swing.JTextField

class EditEntryDialogTest : BaseTestCase() {

    fun `test shows the label and the initial value`() {
        val dialog = disposing(EditEntryDialog("File extension", "Edit Entry", project, "json"))

        assertEquals(listOf("File extension"), labelsOf(dialog))
        assertEquals("json", (labelled(dialog, "File extension") as JTextField).text)
    }

    fun `test ok passes the edited value to the action`() {
        val dialog = disposing(EditEntryDialog("File extension", "Edit Entry", project, "json"))
        var accepted: String? = null
        dialog.action = Consumer { accepted = it }

        (labelled(dialog, "File extension") as JTextField).text = "xml"
        dialog.performOKAction()

        assertEquals("xml", accepted)
    }
}
