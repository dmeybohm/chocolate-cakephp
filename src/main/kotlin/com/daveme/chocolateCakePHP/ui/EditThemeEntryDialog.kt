package com.daveme.chocolateCakePHP.ui

import com.daveme.chocolateCakePHP.ThemeConfig
import com.daveme.chocolateCakePHP.pathNormalize
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.ui.components.JBTextField
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.panel
import com.intellij.util.ui.JBUI
import java.util.function.Consumer
import javax.swing.JComponent

class EditThemeEntryDialog(
    project: Project?,
    title: String,
    initialThemeConfig: ThemeConfig,
) : DialogWrapper(project, true, true) {
    private val themePathTextField = JBTextField(initialThemeConfig.pluginPath)
    private val assetsPathTextField = JBTextField(initialThemeConfig.assetPath)

    var action: Consumer<ThemeConfig>? = null

    val themeConfig: ThemeConfig
        get() = ThemeConfig(
            themePathTextField.text.pathNormalize(),
            assetsPathTextField.text.pathNormalize(),
        )

    init {
        this.title = title
        init()
    }

    override fun getPreferredFocusedComponent(): JComponent = themePathTextField

    override fun createCenterPanel(): JComponent = panel {
        row("Theme Path from composer.json Directory") {
            cell(themePathTextField).align(AlignX.FILL)
        }
        row("Asset Path from Plugin Path") {
            cell(assetsPathTextField).align(AlignX.FILL)
        }
    }.apply {
        preferredSize = JBUI.size(600, preferredSize.height)
    }

    override fun doOKAction() {
        action?.accept(themeConfig)
        super.doOKAction()
    }
}
