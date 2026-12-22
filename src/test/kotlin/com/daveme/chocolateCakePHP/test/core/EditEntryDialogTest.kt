package com.daveme.chocolateCakePHP.test.core

import com.daveme.chocolateCakePHP.test.BaseTestCase
import com.daveme.chocolateCakePHP.ui.EditEntryDialog
import com.intellij.openapi.util.Disposer
import com.intellij.util.ui.UIUtil
import java.util.function.Consumer
import javax.swing.JComponent
import javax.swing.JLabel
import javax.swing.JTextField

class EditEntryDialogTest : BaseTestCase() {

    private fun dialog(initialValue: String): EditEntryDialog {
        val dialog = EditEntryDialog("File extension", "Edit Entry", project, initialValue)
        Disposer.register(testRootDisposable, dialog.disposable)
        return dialog
    }

    fun `test shows the label and the initial value`() {
        val dialog = dialog("json")

        val field = dialog.preferredFocusedComponent as JTextField
        val labels = UIUtil.findComponentsOfType(field.parent as JComponent, JLabel::class.java)
        assertEquals(listOf("File extension"), labels.map { it.text })
        assertEquals("json", field.text)
    }

    fun `test ok passes the edited value to the action`() {
        val dialog = dialog("json")
        var accepted: String? = null
        dialog.action = Consumer { accepted = it }

        (dialog.preferredFocusedComponent as JTextField).text = "xml"
        dialog.performOKAction()

        assertEquals("xml", accepted)
    }
}
