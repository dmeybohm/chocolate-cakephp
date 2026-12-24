package com.daveme.chocolateCakePHP.ui

import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.core.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.core.PluginConfig

data class PluginEntry(
    val pluginName: String,
    val namespace: String,
    val pluginPath: String,
    val assetPath: String = "webroot",
    val srcPath: String = "src",
    val cakeTwo: Boolean = false,
) {
    companion object {
        fun fromPluginConfig(pluginConfig: PluginConfig): PluginEntry =
            when (pluginConfig) {
                is CakeTwoPluginConfig -> PluginEntry(
                    pluginName = pluginConfig.pluginName,
                    namespace = "",
                    pluginPath = pluginConfig.pluginPath,
                    assetPath = pluginConfig.assetPath,
                    srcPath = "",
                    cakeTwo = true,
                )
                is CakeThreeAndLaterPluginConfig -> PluginEntry(
                    pluginName = pluginConfig.pluginName,
                    namespace = pluginConfig.namespace,
                    pluginPath = pluginConfig.pluginPath,
                    assetPath = pluginConfig.assetPath,
                    srcPath = pluginConfig.srcPath,
                )
            }
    }

    fun toPluginConfig(): PluginConfig =
        if (cakeTwo) {
            CakeTwoPluginConfig(
                pluginName = pluginName,
                pluginPath = pluginPath,
                assetPath = assetPath,
            )
        } else {
            CakeThreeAndLaterPluginConfig(
                pluginName = pluginName,
                namespace = namespace,
                pluginPath = pluginPath,
                assetPath = assetPath,
                srcPath = srcPath,
            )
        }
}
