package com.daveme.chocolateCakePHP.ui

import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.requestAllIndexesRebuild
import com.intellij.openapi.options.SearchableConfigurable
import com.intellij.openapi.project.Project
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.panel
import com.intellij.ui.table.TableView
import com.intellij.util.ui.ListTableModel
import org.jetbrains.annotations.VisibleForTesting
import java.util.function.Consumer
import javax.swing.JComponent

private const val EDIT_ENTRY_TITLE = "Data View Extension"
private const val EDIT_ENTRY_LABEL = "Data view extension"

/**
 * The settings page of the data view extensions, such as `json` and `xml`.
 */
class DataViewsForm(private val project: Project) : SearchableConfigurable {
    private lateinit var tableView: TableView<String>
    private lateinit var dataViewTableModel: ListTableModel<String>

    override fun getId(): String = "com.daveme.chocolateCakePHP.DataViewForm"

    override fun getDisplayName(): String = "CakePHP Data Views"

    override fun createComponent(): JComponent {
        dataViewTableModel = dataViewTableModel(Settings.getInstance(project))
        tableView = TableView(dataViewTableModel)

        val decorator = toolbarFor(tableView)
        decorator.setEditAction {
            val selected = tableView.selectedObject ?: return@setEditAction
            val selectedRow = tableView.selectedRow
            val dialog = EditEntryDialog(EDIT_ENTRY_LABEL, EDIT_ENTRY_TITLE, project, selected)
            dialog.action = Consumer { setExtension(it, selectedRow) }
            dialog.show()
        }
        decorator.setAddAction {
            val dialog = EditEntryDialog(EDIT_ENTRY_LABEL, EDIT_ENTRY_TITLE, project, "")
            dialog.action = Consumer { dataViewTableModel.addRow(it) }
            dialog.show()
        }
        decorator.setRemoveAction { dataViewTableModel.removeRow(tableView.selectedRow) }
        decorator.disableUpAction()
        decorator.disableDownAction()

        return panel {
            group("CakePHP Data Views") {
                row {
                    text(
                        "Add any custom data view file extensions you want to check for below. " +
                            "This will be checked when navigating from a controller to a view file " +
                            "corresponding to an action.",
                    )
                }
                row {
                    cell(decorator.createPanel()).align(AlignX.FILL)
                }
            }
        }
    }

    @VisibleForTesting
    internal fun setExtension(extension: String, selectedRow: Int) {
        dataViewTableModel.setItem(selectedRow, extension)
    }

    override fun isModified(): Boolean {
        val settings = Settings.getInstance(project)
        val newSettings = Settings.fromSettings(settings)
        applyToSettings(newSettings)
        return newSettings != settings
    }

    private fun applyToSettings(settings: Settings) {
        settings.loadState(settings.state.copy(dataViewExtensions = dataViewTableModel.items.toList()))
    }

    override fun apply() {
        val settings = Settings.getInstance(project)
        val oldDataViewExtensions = settings.dataViewExtensions

        applyToSettings(settings)

        if (settings.enabled && oldDataViewExtensions != settings.dataViewExtensions) {
            requestAllIndexesRebuild()
        }
    }
}
