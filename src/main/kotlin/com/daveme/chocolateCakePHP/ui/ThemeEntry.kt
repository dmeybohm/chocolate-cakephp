package com.daveme.chocolateCakePHP.ui

import com.daveme.chocolateCakePHP.core.ThemeConfig

data class ThemeEntry(
    val pluginPath: String,
    val assetPath: String = "webroot",
) {
    companion object {
        fun fromThemeConfig(themeConfig: ThemeConfig): ThemeEntry =
            ThemeEntry(
                pluginPath = themeConfig.pluginPath,
                assetPath = themeConfig.assetPath,
            )
    }

    fun toThemeConfig(): ThemeConfig =
        ThemeConfig(
            pluginPath = pluginPath,
            assetPath = assetPath,
        )
}
