package com.daveme.chocolateCakePHP.ui

import com.daveme.chocolateCakePHP.core.PluginConfig
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.ThemeConfig
import com.daveme.chocolateCakePHP.core.defaultPluginConfig
import com.daveme.chocolateCakePHP.core.defaultThemeConfig
import com.daveme.chocolateCakePHP.requestAllIndexesRebuild
import com.intellij.openapi.options.SearchableConfigurable
import com.intellij.openapi.project.Project
import com.intellij.ui.ToolbarDecorator
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.panel
import com.intellij.ui.table.TableView
import com.intellij.util.ui.ListTableModel
import org.jetbrains.annotations.VisibleForTesting
import java.util.function.Consumer
import javax.swing.JComponent

private const val EDIT_PLUGIN_CONFIG_TITLE = "Edit Plugin Config"
private const val EDIT_THEME_CONFIG_TITLE = "Edit Theme Config"

/**
 * The settings page of the app's plugins and themes.
 */
class PluginForm(private val project: Project) : SearchableConfigurable {
    private lateinit var pluginTableView: TableView<PluginEntry>
    private lateinit var themeTableView: TableView<ThemeEntry>
    private lateinit var pluginTableModel: ListTableModel<PluginEntry>
    private lateinit var themeTableModel: ListTableModel<ThemeEntry>

    override fun getId(): String = "com.daveme.chocolateCakePHP.PluginForm"

    override fun getDisplayName(): String = "Plugins"

    override fun createComponent(): JComponent {
        val settings = Settings.getInstance(project)
        pluginTableModel = pluginTableModel(settings)
        themeTableModel = themeTableModel(settings)

        pluginTableView = TableView(pluginTableModel)
        val pluginDecorator = toolbarFor(pluginTableView)
        setupPluginTableToolbar(pluginDecorator)

        themeTableView = TableView(themeTableModel)
        val themeDecorator = toolbarFor(themeTableView)
        setupThemeTableToolbar(themeDecorator)

        return panel {
            group("Plugins") {
                row {
                    text("Add configuration for each plugin you want to add autocomplete for below.")
                }
                row {
                    comment(
                        "Plugin paths are relative to the directory containing composer.json " +
                            "(e.g. <code>plugins/MyPlugin</code> for CakePHP 3+, " +
                            "<code>app/Plugin/MyPlugin</code> for CakePHP 2).",
                    )
                }
                row {
                    cell(pluginDecorator.createPanel()).align(AlignX.FILL)
                }
            }
            group("Themes") {
                row {
                    text("Add configuration for each theme you want to add navigation for below.")
                }
                row {
                    comment(
                        "Theme paths are relative to the directory containing composer.json " +
                            "(e.g. <code>app/View/Themed/MyTheme</code> for CakePHP 2).",
                    )
                }
                row {
                    cell(themeDecorator.createPanel()).align(AlignX.FILL)
                }
            }
        }
    }

    private fun setupPluginTableToolbar(decorator: ToolbarDecorator) {
        decorator.setEditAction {
            val selected = pluginTableView.selectedObject ?: return@setEditAction
            val selectedRow = pluginTableView.selectedRow
            val dialog = EditPluginEntryDialog(
                project,
                EDIT_PLUGIN_CONFIG_TITLE,
                selected.toPluginConfig(),
                pluginTableModel.items,
                selectedRow,
            )
            dialog.action = Consumer { setPluginConfig(it, selectedRow) }
            dialog.show()
        }

        decorator.setAddAction {
            val dialog = EditPluginEntryDialog(
                project,
                EDIT_PLUGIN_CONFIG_TITLE,
                defaultPluginConfig(),
                pluginTableModel.items,
                -1,
            )
            dialog.action = Consumer {
                pluginTableModel.addRow(PluginEntry.fromPluginConfig(it))
                setPluginConfig(it, pluginTableModel.rowCount - 1)
            }
            dialog.show()
        }

        decorator.setRemoveAction { pluginTableModel.removeRow(pluginTableView.selectedRow) }
        decorator.disableUpDownActions()
    }

    private fun setupThemeTableToolbar(decorator: ToolbarDecorator) {
        decorator.setEditAction {
            val selected = themeTableView.selectedObject ?: return@setEditAction
            val selectedRow = themeTableView.selectedRow
            val dialog = EditThemeEntryDialog(project, EDIT_THEME_CONFIG_TITLE, selected.toThemeConfig())
            dialog.action = Consumer { setThemeConfig(it, selectedRow) }
            dialog.show()
        }

        decorator.setAddAction {
            val dialog = EditThemeEntryDialog(project, EDIT_THEME_CONFIG_TITLE, defaultThemeConfig())
            dialog.action = Consumer {
                themeTableModel.addRow(ThemeEntry.fromThemeConfig(it))
                setThemeConfig(it, themeTableView.rowCount - 1)
            }
            dialog.show()
        }

        decorator.setRemoveAction { themeTableModel.removeRow(themeTableView.selectedRow) }
        decorator.disableUpDownActions()
    }

    @VisibleForTesting
    internal fun setPluginConfig(pluginConfig: PluginConfig, selectedRow: Int) {
        val entry = PluginEntry.fromPluginConfig(pluginConfig)
        val needsBackslash = !entry.cakeTwo && !entry.namespace.startsWith("\\")
        pluginTableModel.setItem(
            selectedRow,
            if (needsBackslash) entry.copy(namespace = "\\" + entry.namespace) else entry,
        )
    }

    @VisibleForTesting
    internal fun setThemeConfig(themeConfig: ThemeConfig, selectedRow: Int) {
        themeTableModel.setItem(selectedRow, ThemeEntry.fromThemeConfig(themeConfig))
    }

    override fun isModified(): Boolean {
        val settings = Settings.getInstance(project)
        val newSettings = Settings.fromSettings(settings)
        applyToSettings(newSettings)
        return newSettings != settings
    }

    private fun applyToSettings(settings: Settings) {
        settings.loadState(
            settings.state.copy(
                pluginConfigs = pluginTableModel.items.map { it.toPluginConfig() },
                themeConfigs = themeTableModel.items.map { it.toThemeConfig() },
                // Clear legacy lists:
                pluginNamespaces = listOf(),
            ),
        )
    }

    override fun apply() {
        val settings = Settings.getInstance(project)
        val oldPluginConfigs = settings.pluginConfigs
        val oldThemeConfigs = settings.themeConfigs

        applyToSettings(settings)

        if (settings.enabled &&
            (oldPluginConfigs != settings.pluginConfigs || oldThemeConfigs != settings.themeConfigs)
        ) {
            requestAllIndexesRebuild()
        }
    }
}
