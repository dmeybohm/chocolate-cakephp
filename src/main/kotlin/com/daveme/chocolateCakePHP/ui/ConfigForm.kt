package com.daveme.chocolateCakePHP.ui

import com.daveme.chocolateCakePHP.cake.detectedCakeTwoRoutingPrefixes
import com.daveme.chocolateCakePHP.core.Settings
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

/**
 * The main settings page: the CakePHP versions, and the namespace and directories of the app.
 */
class ConfigForm(private val project: Project) : SearchableConfigurable {
    private val composerJsonPathTextField = JBTextField()
    private val enableAutoDetectCheckBox = JBCheckBox("Auto-detect CakePHP from composer.json")

    private val cakeThreeOrLaterDetectedLabel = JBLabel()
    private val forceEnableCakeThreeOrLaterCheckBox = JBCheckBox("Force enable CakePHP 3+ for this project")
    private val appNamespaceTextField = JBTextField()
    private val appDirectoryTextField = JBTextField()
    private val templateExtensionTextField = JBTextField()
    private val cakeVersionComboBox = ComboBox(arrayOf(3, 4, 5, 6))

    private val cakeTwoDetectedLabel = JBLabel()
    private val enableCakeTwoSupportCheckBox = JBCheckBox("Force enable CakePHP 2 for this project")
    private val cakeTwoAppDirectoryTextField = JBTextField()
    private val cakeTwoTemplateExtensionTextField = JBTextField()

    // One prefix per line when expanded, comma separated when not:
    private val cakeTwoRoutingPrefixesTextField = ExpandableTextField(
        { text -> StringUtil.split(text, ",").map { it.trim() } },
        { lines -> lines.joinToString(", ") },
    ).apply {
        // The same font as the other fields, so the same number of columns is as wide:
        setMonospaced(false)
    }
    private val cakeTwoRoutingPrefixesDetectedLabel = JBLabel()

    private lateinit var cakeThreeOrLaterRows: RowsRange
    private lateinit var cakeThreeOrLaterEditableRows: List<Row>
    private lateinit var cakeTwoRows: RowsRange

    override fun getId(): String = "ChocolateCakePHP.ConfigForm"

    override fun getDisplayName(): String = "Chocolate CakePHP"

    override fun createComponent(): JComponent {
        val defaults = Settings.getDefaults(project)

        val componentPanel = panel {
            composerJsonSection(defaults)
            cakeThreeOrLaterSection(defaults)
            cakeTwoSection(defaults)
        }

        cakeTwoRoutingPrefixesTextField.toolTipText = ROUTING_PREFIXES_TOOLTIP
        cakeTwoRoutingPrefixesDetectedLabel.toolTipText =
            "The prefixes found in Config/core.php, Config/bootstrap.php and Config/routes.php"

        loadSettingsToUI(Settings.getInstance(project))

        forceEnableCakeThreeOrLaterCheckBox.addActionListener { updateCakeThreeOrLaterSettingsVisibility() }
        enableAutoDetectCheckBox.addActionListener {
            updateCakeThreeOrLaterSettingsVisibility()
            updateCakeTwoSettingsVisibility()
        }
        enableCakeTwoSupportCheckBox.addActionListener { updateCakeTwoSettingsVisibility() }

        return componentPanel
    }

    private fun Panel.composerJsonSection(defaults: Settings) {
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
    }

    private fun Panel.cakeThreeOrLaterSection(defaults: Settings) {
        heading("CakePHP 3+", cakeThreeOrLaterDetectedLabel)
        row {
            cell(forceEnableCakeThreeOrLaterCheckBox)
        }
        cakeThreeOrLaterRows = rowsRange {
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
            cakeThreeOrLaterEditableRows = listOf(namespaceRow, directoryRow, extensionRow)
            row("CakePHP Version") {
                cell(cakeVersionComboBox)
                    .comment(
                        "The major version to assume when composer.json does not give one. " +
                            "Routing prefixes are read case-sensitively from CakePHP 5 on."
                    )
            }
        }
    }

    private fun Panel.cakeTwoSection(defaults: Settings) {
        heading("CakePHP 2", cakeTwoDetectedLabel)
        row {
            cell(enableCakeTwoSupportCheckBox)
        }
        cakeTwoRows = rowsRange {
            row("App Directory") {
                cell(cakeTwoAppDirectoryTextField).columns(COLUMNS_LARGE)
                defaultButton(cakeTwoAppDirectoryTextField, defaults.cakeTwoAppDirectory)
            }
            row("Template Extension") {
                cell(cakeTwoTemplateExtensionTextField).columns(COLUMNS_LARGE)
                defaultButton(cakeTwoTemplateExtensionTextField, defaults.cakeTwoTemplateExtension)
            }
            row(JBLabel("Routing Prefixes").apply { toolTipText = ROUTING_PREFIXES_TOOLTIP }) {
                cell(cakeTwoRoutingPrefixesTextField).columns(COLUMNS_LARGE)
            }
            row("") {
                cell(cakeTwoRoutingPrefixesDetectedLabel)
            }
        }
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

        forceEnableCakeThreeOrLaterCheckBox.isSelected = settings.cakeThreeOrLaterForceEnabled
        enableAutoDetectCheckBox.isSelected = settings.autoDetect
        showDetected(
            cakeThreeOrLaterDetectedLabel,
            settings.cakeThreeOrLaterDetected,
            settings.cakeThreeOrLaterDetectedMajorVersion,
        )
        updateCakeThreeOrLaterSettingsVisibility()
        cakeVersionComboBox.selectedItem = settings.state.cakeMajorVersion
        appDirectoryTextField.text = settings.appDirectory
        appNamespaceTextField.text = settings.appNamespace
        templateExtensionTextField.text = settings.cakeTemplateExtension

        showDetected(cakeTwoDetectedLabel, settings.cakeTwoDetected, null)
        enableCakeTwoSupportCheckBox.isSelected = settings.cakeTwoForceEnabled
        updateCakeTwoSettingsVisibility()
        cakeTwoTemplateExtensionTextField.text = settings.cakeTwoTemplateExtension
        cakeTwoAppDirectoryTextField.text = settings.cakeTwoAppDirectory
        cakeTwoRoutingPrefixesTextField.text = settings.state.cakeTwoRoutingPrefixes
        val detectedPrefixes = ApplicationManager.getApplication().runReadAction(Computable {
            detectedCakeTwoRoutingPrefixes(settings)
        })
        cakeTwoRoutingPrefixesDetectedLabel.text =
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
            cakeThreeOrLaterForceEnabled = forceEnableCakeThreeOrLaterCheckBox.isSelected,
            appDirectory = appDirectoryTextField.text.pathNormalize(),
            cakeTemplateExtension = templateExtensionTextField.text,
            appNamespace = appNamespaceTextField.text,
            cakeTwoForceEnabled = enableCakeTwoSupportCheckBox.isSelected,
            cakeTwoTemplateExtension = cakeTwoTemplateExtensionTextField.text,
            cakeTwoAppDirectory = cakeTwoAppDirectoryTextField.text.pathNormalize(),
            cakeTwoRoutingPrefixes = cakeTwoRoutingPrefixesTextField.text.trim(),
        )
        (cakeVersionComboBox.selectedItem as Int?)?.let { newState.cakeMajorVersion = it }

        settings.loadState(newState)
    }

    private fun updateCakeThreeOrLaterSettingsVisibility() {
        cakeThreeOrLaterRows.visible(
            enableAutoDetectCheckBox.isSelected || forceEnableCakeThreeOrLaterCheckBox.isSelected
        )
        updateCakeThreeOrLaterSettingEditability()
    }

    private fun updateCakeTwoSettingsVisibility() {
        cakeTwoRows.visible(enableAutoDetectCheckBox.isSelected || enableCakeTwoSupportCheckBox.isSelected)
    }

    private fun updateCakeThreeOrLaterSettingEditability() {
        val editable = forceEnableCakeThreeOrLaterCheckBox.isSelected
        cakeThreeOrLaterEditableRows.forEach { it.enabled(editable) }
    }

    override fun isModified(): Boolean {
        val originalSettings = Settings.getInstance(project)
        val newSettings = Settings.fromSettings(originalSettings)

        applyToSettings(newSettings)
        return newSettings != originalSettings
    }

    override fun apply() {
        val settings = Settings.getInstance(project)

        val wasCakeTwoEnabled = settings.cakeTwoEnabled
        val wasCakeThreeOrLaterEnabled = settings.cakeThreeOrLaterEnabled
        val wasCakeThreeOrLaterForceEnabled = settings.cakeThreeOrLaterForceEnabled
        val oldTemplateExt = settings.cakeTemplateExtension
        val oldCakeTwoTemplateExt = settings.cakeTwoTemplateExtension
        val oldAppDir = settings.appDirectory
        val oldCakeTwoAppDir = settings.cakeTwoAppDirectory
        val oldAppNamespace = settings.appNamespace
        val oldComposerJsonPath = settings.composerJsonPath

        val namespace = appNamespaceTextField.text
        if (settings.autoDetect && namespace.isNotEmpty() && !namespace.startsWith("\\")) {
            appNamespaceTextField.text = "\\" + namespace
        }

        applyToSettings(settings)

        val enableFlagsChanged = wasCakeTwoEnabled != settings.cakeTwoEnabled ||
            wasCakeThreeOrLaterEnabled != settings.cakeThreeOrLaterEnabled ||
            wasCakeThreeOrLaterForceEnabled != settings.cakeThreeOrLaterForceEnabled

        val indexedSettingsChanged = settings.enabled && (
            oldTemplateExt != settings.cakeTemplateExtension ||
                oldCakeTwoTemplateExt != settings.cakeTwoTemplateExtension ||
                oldAppDir != settings.appDirectory ||
                oldCakeTwoAppDir != settings.cakeTwoAppDirectory ||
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
