package com.daveme.chocolateCakePHP.ui

import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.ui.components.JBTextField
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.COLUMNS_MEDIUM
import com.intellij.ui.dsl.builder.columns
import com.intellij.ui.dsl.builder.panel
import java.util.function.Consumer
import javax.swing.JComponent

class EditEntryDialog(
    private val fieldLabelText: String,
    title: String,
    project: Project?,
    initialValue: String,
) : DialogWrapper(project, true, true) {
    private val fieldValueTextField = JBTextField(initialValue)

    var action: Consumer<String>? = null

    init {
        this.title = title
        init()
    }

    override fun getPreferredFocusedComponent(): JComponent = fieldValueTextField

    override fun createCenterPanel(): JComponent = panel {
        row(fieldLabelText) {
            cell(fieldValueTextField)
                .columns(COLUMNS_MEDIUM)
                .align(AlignX.FILL)
        }
    }

    override fun doOKAction() {
        action?.accept(fieldValueTextField.text)
        super.doOKAction()
    }
}
