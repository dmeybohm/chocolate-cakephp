package com.daveme.chocolateCakePHP.ui

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.detectedCakeTwoRoutingPrefixes
import com.daveme.chocolateCakePHP.pathNormalize
import com.daveme.chocolateCakePHP.rebuildIndexesIfStateChanged
import com.daveme.chocolateCakePHP.rememberIndexedState
import com.daveme.chocolateCakePHP.requestAllIndexesRebuild
import com.intellij.icons.AllIcons
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.options.SearchableConfigurable
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.util.Computable
import com.intellij.openapi.util.text.StringUtil
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBTextField
import com.intellij.ui.components.fields.ExpandableTextField
import com.intellij.ui.dsl.builder.COLUMNS_LARGE
import com.intellij.ui.dsl.builder.Panel
import com.intellij.ui.dsl.builder.Row
import com.intellij.ui.dsl.builder.RowsRange
import com.intellij.ui.dsl.builder.TopGap
import com.intellij.ui.dsl.builder.columns
import com.intellij.ui.dsl.builder.panel
import com.intellij.util.ui.JBFont
import javax.swing.JComponent
import javax.swing.JLabel
import javax.swing.JTextField

private const val ROUTING_PREFIXES_TOOLTIP = "Comma separated, added to the detected prefixes"

class ConfigForm(private val project: Project) : SearchableConfigurable {
    private val composerJsonPathTextField = JBTextField()
    private val enableAutoDetectCheckBox = JBCheckBox("Auto-detect CakePHP from composer.json")

    private val cake3DetectedLabel = JBLabel()
    private val forceEnableCakePHP3CheckBox = JBCheckBox("Force enable CakePHP 3+ for this project")
    private val appNamespaceTextField = JBTextField()
    private val appDirectoryTextField = JBTextField()
    private val templateExtensionTextField = JBTextField()
    private val cakeVersionComboBox = ComboBox(arrayOf(3, 4, 5, 6))

    private val cake2DetectedLabel = JBLabel()
    private val enableCake2SupportCheckBox = JBCheckBox("Force enable CakePHP 2 for this project")
    private val cake2AppDirectoryTextField = JBTextField()
    private val cake2TemplateExtensionTextField = JBTextField()

    // One prefix per line when expanded, comma separated when not:
    private val cake2RoutingPrefixesTextField = ExpandableTextField(
        { text -> StringUtil.split(text, ",").map { it.trim() } },
        { lines -> lines.joinToString(", ") },
    ).apply {
        // The same font as the other fields, so the same number of columns is as wide:
        setMonospaced(false)
    }
    private val cake2RoutingPrefixesDetectedLabel = JBLabel()

    private lateinit var cake3Rows: RowsRange
    private lateinit var cake3EditableRows: List<Row>
    private lateinit var cake2Rows: RowsRange

    override fun getId(): String = "ChocolateCakePHP.ConfigForm"

    override fun getDisplayName(): String = "Chocolate CakePHP"

    override fun createComponent(): JComponent {
        val defaults = Settings.getDefaults(project)

        val panel = panel {
            row("composer.json") {
                cell(composerJsonPathTextField)
                    .columns(COLUMNS_LARGE)
                    .comment(
                        "The composer.json of the CakePHP application, relative to the project " +
                            "directory (e.g. <code>app/composer.json</code>). CakePHP is auto-detected " +
                            "from it, and plugin and theme paths are relative to the directory " +
                            "containing it."
                    )
                defaultButton(composerJsonPathTextField, defaults.composerJsonPath)
            }
            row("") {
                cell(enableAutoDetectCheckBox)
            }

            heading("CakePHP 3+", cake3DetectedLabel)
            row {
                cell(forceEnableCakePHP3CheckBox)
            }
            cake3Rows = rowsRange {
                val namespaceRow = row("App Namespace") {
                    cell(appNamespaceTextField)
                        .columns(COLUMNS_LARGE)
                        .comment(
                            "Classes under this namespace will be available for autocomplete. " +
                                "This is auto-detected. Force enable Cake 3 support to edit."
                        )
                    defaultButton(appNamespaceTextField, defaults.appNamespace)
                }
                val directoryRow = row("App Directory") {
                    cell(appDirectoryTextField)
                        .columns(COLUMNS_LARGE)
                        .comment("This is the top-level directory where your source code is located.")
                    defaultButton(appDirectoryTextField, defaults.appDirectory)
                }
                val extensionRow = row("Template Extension") {
                    cell(templateExtensionTextField)
                        .columns(COLUMNS_LARGE)
                        .comment(
                            "This is the extension used for view files. By default this is " +
                                "<b>ctp</b>. <b>NOTE:</b> this is only for CakePHP 3. For CakePHP 4+, " +
                                "<b>php</b> extension is used."
                        )
                    defaultButton(templateExtensionTextField, defaults.cakeTemplateExtension)
                }
                cake3EditableRows = listOf(namespaceRow, directoryRow, extensionRow)
                row("CakePHP Version") {
                    cell(cakeVersionComboBox)
                        .comment(
                            "The major version to assume when composer.json does not give one. " +
                                "Routing prefixes are read case-sensitively from CakePHP 5 on."
                        )
                }
            }

            heading("CakePHP 2", cake2DetectedLabel)
            row {
                cell(enableCake2SupportCheckBox)
            }
            cake2Rows = rowsRange {
                row("App Directory") {
                    cell(cake2AppDirectoryTextField).columns(COLUMNS_LARGE)
                    defaultButton(cake2AppDirectoryTextField, defaults.cake2AppDirectory)
                }
                row("Template Extension") {
                    cell(cake2TemplateExtensionTextField).columns(COLUMNS_LARGE)
                    defaultButton(cake2TemplateExtensionTextField, defaults.cake2TemplateExtension)
                }
                row(JBLabel("Routing Prefixes").apply { toolTipText = ROUTING_PREFIXES_TOOLTIP }) {
                    cell(cake2RoutingPrefixesTextField).columns(COLUMNS_LARGE)
                }
                row("") {
                    cell(cake2RoutingPrefixesDetectedLabel)
                }
            }
        }

        cake2RoutingPrefixesTextField.toolTipText = ROUTING_PREFIXES_TOOLTIP
        cake2RoutingPrefixesDetectedLabel.toolTipText =
            "The prefixes found in Config/core.php, Config/bootstrap.php and Config/routes.php"

        loadSettingsToUI(Settings.getInstance(project))

        forceEnableCakePHP3CheckBox.addActionListener { updateCake3SettingsVisibility() }
        enableAutoDetectCheckBox.addActionListener {
            updateCake3SettingsVisibility()
            updateCake2SettingsVisibility()
        }
        enableCake2SupportCheckBox.addActionListener { updateCake2SettingsVisibility() }

        return panel
    }

    private fun Panel.heading(title: String, detectedLabel: JLabel) {
        row(JBLabel(title).apply { font = JBFont.label().asBold() }) {
            cell(detectedLabel)
        }.topGap(TopGap.MEDIUM)
        separator()
    }

    private fun Row.defaultButton(field: JTextField, default: String) {
        button("Default") { field.text = default }
    }

    private fun loadSettingsToUI(settings: Settings) {
        composerJsonPathTextField.text = settings.composerJsonPath

        forceEnableCakePHP3CheckBox.isSelected = settings.cake3ForceEnabled
        enableAutoDetectCheckBox.isSelected = settings.autoDetect
        showDetected(cake3DetectedLabel, settings.cake3Detected, settings.cake3DetectedMajorVersion)
        updateCake3SettingsVisibility()
        cakeVersionComboBox.selectedItem = settings.state.cakeMajorVersion
        appDirectoryTextField.text = settings.appDirectory
        appNamespaceTextField.text = settings.appNamespace
        templateExtensionTextField.text = settings.cakeTemplateExtension

        showDetected(cake2DetectedLabel, settings.cake2Detected, null)
        enableCake2SupportCheckBox.isSelected = settings.cake2ForceEnabled
        updateCake2SettingsVisibility()
        cake2TemplateExtensionTextField.text = settings.cake2TemplateExtension
        cake2AppDirectoryTextField.text = settings.cake2AppDirectory
        cake2RoutingPrefixesTextField.text = settings.state.cake2RoutingPrefixes
        val detectedPrefixes = ApplicationManager.getApplication().runReadAction(Computable {
            detectedCakeTwoRoutingPrefixes(project, settings)
        })
        cake2RoutingPrefixesDetectedLabel.text =
            "Detected: " + if (detectedPrefixes.isEmpty()) "none" else detectedPrefixes.joinToString(", ")
    }

    private fun showDetected(label: JLabel, detected: Boolean, majorVersion: Int?) {
        label.text = when {
            !detected -> "Detected: no"
            majorVersion == null -> "Detected: yes"
            else -> "Detected: CakePHP $majorVersion"
        }
        label.icon = if (detected) AllIcons.General.InspectionsOK else AllIcons.General.Error
    }

    private fun applyToSettings(settings: Settings) {
        val newState = settings.state.copy(
            composerJsonPath = composerJsonPathTextField.text.pathNormalize(),
            autoDetect = enableAutoDetectCheckBox.isSelected,
            cake3ForceEnabled = forceEnableCakePHP3CheckBox.isSelected,
            appDirectory = appDirectoryTextField.text.pathNormalize(),
            cakeTemplateExtension = templateExtensionTextField.text,
            appNamespace = appNamespaceTextField.text,
            cake2ForceEnabled = enableCake2SupportCheckBox.isSelected,
            cake2TemplateExtension = cake2TemplateExtensionTextField.text,
            cake2AppDirectory = cake2AppDirectoryTextField.text.pathNormalize(),
            cake2RoutingPrefixes = cake2RoutingPrefixesTextField.text.trim(),
        )
        (cakeVersionComboBox.selectedItem as Int?)?.let { newState.cakeMajorVersion = it }

        settings.loadState(newState)
    }

    private fun updateCake3SettingsVisibility() {
        cake3Rows.visible(enableAutoDetectCheckBox.isSelected || forceEnableCakePHP3CheckBox.isSelected)
        updateCake3SettingEditability()
    }

    private fun updateCake2SettingsVisibility() {
        cake2Rows.visible(enableAutoDetectCheckBox.isSelected || enableCake2SupportCheckBox.isSelected)
    }

    private fun updateCake3SettingEditability() {
        val editable = forceEnableCakePHP3CheckBox.isSelected
        cake3EditableRows.forEach { it.enabled(editable) }
    }

    override fun isModified(): Boolean {
        val originalSettings = Settings.getInstance(project)
        val newSettings = Settings.fromSettings(originalSettings)

        applyToSettings(newSettings)
        return newSettings != originalSettings
    }

    override fun apply() {
        val settings = Settings.getInstance(project)

        val wasCake2Enabled = settings.cake2Enabled
        val wasCake3Enabled = settings.cake3Enabled
        val wasCake3ForceEnabled = settings.cake3ForceEnabled
        val oldTemplateExt = settings.cakeTemplateExtension
        val oldCake2TemplateExt = settings.cake2TemplateExtension
        val oldAppDir = settings.appDirectory
        val oldCake2AppDir = settings.cake2AppDirectory
        val oldAppNamespace = settings.appNamespace
        val oldComposerJsonPath = settings.composerJsonPath

        // Ensure namespace starts with backslash:
        val namespace = appNamespaceTextField.text
        if (settings.autoDetect && namespace.isNotEmpty() && !namespace.startsWith("\\")) {
            appNamespaceTextField.text = "\\" + namespace
        }

        applyToSettings(settings)

        val enableFlagsChanged = wasCake2Enabled != settings.cake2Enabled ||
            wasCake3Enabled != settings.cake3Enabled ||
            wasCake3ForceEnabled != settings.cake3ForceEnabled

        val indexedSettingsChanged = settings.enabled && (
            oldTemplateExt != settings.cakeTemplateExtension ||
                oldCake2TemplateExt != settings.cake2TemplateExtension ||
                oldAppDir != settings.appDirectory ||
                oldCake2AppDir != settings.cake2AppDirectory ||
                oldAppNamespace != settings.appNamespace ||
                oldComposerJsonPath != settings.composerJsonPath
            )

        // The major version is set here but not checked above, so the recorded state catches it:
        if (enableFlagsChanged || indexedSettingsChanged) {
            requestAllIndexesRebuild()
            rememberIndexedState(project)
        } else {
            rebuildIndexesIfStateChanged(project)
        }
    }
}
