package com.daveme.chocolateCakePHP.ui

import com.daveme.chocolateCakePHP.PluginConfig
import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.PluginEntry
import com.daveme.chocolateCakePHP.effectivePluginName
import com.daveme.chocolateCakePHP.pathNormalize
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBTextField
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.Row
import com.intellij.ui.dsl.builder.panel
import com.intellij.util.ui.JBUI
import java.util.function.Consumer
import javax.swing.JComponent

private const val CAKE_THREE_AND_LATER_VERSION = "CakePHP 3+"
private const val CAKE_TWO_VERSION = "CakePHP 2"
private const val PLUGIN_NAME_TOOLTIP =
    "The name used in CakePHP dot notation, e.g., 'MyPlugin' for MyPlugin.element_name"

class EditPluginEntryDialog(
    project: Project?,
    title: String,
    initialPluginConfig: PluginConfig,
    private val existingEntries: List<PluginEntry>,
    private val editingIndex: Int,
) : DialogWrapper(project, true, true) {
    private val versionComboBox = ComboBox(arrayOf(CAKE_THREE_AND_LATER_VERSION, CAKE_TWO_VERSION))
    private val pluginNameTextField = JBTextField()
    private val namespaceTextField = JBTextField()
    private val pluginPathTextField = JBTextField()
    private val sourcePathTextField = JBTextField()
    private val assetsPathTextField = JBTextField()

    private lateinit var namespaceRow: Row
    private lateinit var sourcePathRow: Row

    var action: Consumer<PluginConfig>? = null

    val pluginConfig: PluginConfig
        get() = PluginEntry(
            pluginNameTextField.text,
            namespaceTextField.text,
            pluginPathTextField.text.pathNormalize(),
            assetsPathTextField.text.pathNormalize(),
            sourcePathTextField.text.pathNormalize(),
            isCakeTwoSelected,
        ).toPluginConfig()

    private val isCakeTwoSelected: Boolean
        get() = versionComboBox.selectedItem == CAKE_TWO_VERSION

    init {
        val initialEntry = PluginEntry.fromPluginConfig(initialPluginConfig)
        val cakeTwo = if (editingIndex >= 0)
            initialEntry.cakeTwo
        else
            project != null && Settings.getInstance(project).pluginPathIsCakeTwo(initialEntry.pluginPath)
        versionComboBox.selectedItem = if (cakeTwo) CAKE_TWO_VERSION else CAKE_THREE_AND_LATER_VERSION

        pluginNameTextField.text = initialEntry.pluginName
        pluginNameTextField.toolTipText = PLUGIN_NAME_TOOLTIP
        namespaceTextField.text = initialEntry.namespace
        pluginPathTextField.text = initialEntry.pluginPath
        sourcePathTextField.text = initialEntry.srcPath.ifEmpty { "src" }
        assetsPathTextField.text = initialEntry.assetPath

        this.title = title
        init()
    }

    override fun createCenterPanel(): JComponent {
        val panel = panel {
            row("CakePHP Version") {
                cell(versionComboBox)
            }
            row(JBLabel("Plugin Name").apply { toolTipText = PLUGIN_NAME_TOOLTIP }) {
                cell(pluginNameTextField).align(AlignX.FILL)
            }
            namespaceRow = row("Plugin Namespace (Optional)") {
                cell(namespaceTextField).align(AlignX.FILL)
            }
            row("Plugin Path from composer.json Directory") {
                cell(pluginPathTextField).align(AlignX.FILL)
            }
            sourcePathRow = row("Source Path from Plugin Path") {
                cell(sourcePathTextField).align(AlignX.FILL)
            }
            row("Asset Path from Plugin Path") {
                cell(assetsPathTextField).align(AlignX.FILL)
            }
        }
        panel.preferredSize = JBUI.size(600, panel.preferredSize.height)

        versionComboBox.addActionListener { updateFieldVisibility() }
        updateFieldVisibility()
        return panel
    }

    private fun updateFieldVisibility() {
        val cakeThreeOrLater = !isCakeTwoSelected
        namespaceRow.visible(cakeThreeOrLater)
        sourcePathRow.visible(cakeThreeOrLater)
    }

    override fun doOKAction() {
        if (isCakeTwoSelected && pluginNameTextField.text.isBlank()) {
            val fromPath = pluginPathTextField.text.pathNormalize().trimEnd('/')
            pluginNameTextField.text = fromPath.substringAfterLast('/')
            if (pluginNameTextField.text.isBlank()) {
                setErrorText("A CakePHP 2 plugin needs a name.", pluginNameTextField)
                return
            }
        }

        val newConfig = pluginConfig
        val newName = newConfig.effectivePluginName()

        if (newName.isNotEmpty()) {
            for ((i, entry) in existingEntries.withIndex()) {
                if (i == editingIndex) continue
                if (newName == entry.toPluginConfig().effectivePluginName()) {
                    setErrorText("A plugin with the name '$newName' already exists.", pluginNameTextField)
                    return
                }
            }
        }

        action?.accept(newConfig)
        super.doOKAction()
    }

    override fun getPreferredFocusedComponent(): JComponent = pluginNameTextField
}
