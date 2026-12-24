package com.daveme.chocolateCakePHP.ui

import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.core.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.core.PluginConfig

data class PluginEntry(
    var pluginName: String,
    var namespace: String,
    var pluginPath: String,
    var assetPath: String = "webroot",
    var srcPath: String = "src",
    var cakeTwo: Boolean = false,
) {
    companion object {
        @JvmStatic
        fun fromPluginConfig(pluginConfig: PluginConfig): PluginEntry {
            return when (pluginConfig) {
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
    }

    fun toPluginConfig(): PluginConfig {
        return if (cakeTwo) {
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
                srcPath = srcPath
            )
        }
    }
}
