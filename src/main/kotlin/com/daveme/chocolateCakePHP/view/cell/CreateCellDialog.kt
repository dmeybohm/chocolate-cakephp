package com.daveme.chocolateCakePHP.view.cell

import com.daveme.chocolateCakePHP.files.findRelativeFile
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.openapi.ui.ValidationInfo
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBTextField
import com.intellij.util.ui.FormBuilder
import com.intellij.util.ui.JBUI
import javax.swing.JComponent

/**
 * Asks where to create the class and the templates of a missing cell.
 */
class CreateCellDialog(
    private val project: Project,
    private val missingCell: MissingCell,
) : DialogWrapper(project) {

    private val defaults = CreateCellChoices.defaultsOf(missingCell)

    private val classPathField = JBTextField(defaults.classPath, 50)

    private val templateRows = missingCell.templates.mapIndexed { index, template ->
        val choice = defaults.templates[index]
        val checkBox = JBCheckBox(if (template.exists) "Template exists" else "Create template", choice.create)
        val pathField = JBTextField(choice.path, 50)
        if (template.exists) {
            checkBox.isEnabled = false
            pathField.isEnabled = false
        } else {
            checkBox.addItemListener { pathField.isEnabled = checkBox.isSelected }
        }
        checkBox to pathField
    }

    init {
        title = "Create Cell '${missingCell.cellName.name}'"
        init()
        initValidation()
    }

    /**
     * The files chosen to create.
     */
    val choices: CreateCellChoices
        get() = CreateCellChoices(
            classPathField.text.trim(),
            templateRows.mapIndexed { index, (checkBox, pathField) ->
                TemplateChoice(pathField.text.trim(), checkBox.isSelected && !missingCell.templates[index].exists)
            },
        )

    override fun getPreferredFocusedComponent(): JComponent = classPathField

    override fun createCenterPanel(): JComponent {
        val builder = FormBuilder.createFormBuilder()
            .addComponent(JBLabel("Class ${missingCell.classFqn.removePrefix("\\")}"))
            .addLabeledComponent("Class path:", classPathField)
        for ((checkBox, pathField) in templateRows) {
            builder.addVerticalGap(JBUI.scale(4))
            builder.addLabeledComponent(checkBox, pathField)
        }
        return builder.panel
    }

    override fun doValidateAll(): List<ValidationInfo> {
        val projectDir = project.guessProjectDir()
        val problems = choices.problems(missingCell) { path ->
            findRelativeFile(projectDir, path) != null
        }
        return problems.map { problem ->
            val component = when (val field = problem.field) {
                CreateCellField.Class -> classPathField
                is CreateCellField.Template -> templateRows[field.index].second
            }
            val info = ValidationInfo(problem.message, component)
            if (problem.isError) info else info.asWarning().withOKEnabled()
        }
    }
}
