package com.daveme.chocolateCakePHP.core

import com.intellij.util.xmlb.annotations.Property
import com.intellij.util.xmlb.annotations.Tag

/**
 * A directory of the project that holds a plugin or a theme, with its assets.
 */
interface ThemeOrPluginConfig {
    val pluginPath: String
    val assetPath: String
}

/**
 * A plugin entry as stored in the settings.
 */
sealed interface StoredPluginConfig

/**
 * A configured plugin.
 */
sealed interface PluginConfig : ThemeOrPluginConfig, StoredPluginConfig {
    val pluginName: String
}

/**
 * A CakePHP 2 plugin, whose classes are global and whose templates are under `View`.
 */
@Tag("CakeTwoPluginConfig")
data class CakeTwoPluginConfig(

    @Property
    override val pluginName: String = "",

    @Property
    override val pluginPath: String = "",

    @Property
    override val assetPath: String = "webroot",
) : PluginConfig

/**
 * A CakePHP 3 or later plugin, whose classes are under a namespace.
 */
@Tag("CakeThreePluginConfig")
data class CakeThreeAndLaterPluginConfig(

    @Property
    override val pluginName: String = "",

    @Property
    val namespace: String = "",

    @Property
    val srcPath: String = "src",

    @Property
    override val pluginPath: String = "",

    @Property
    override val assetPath: String = "webroot",
) : PluginConfig

/**
 * A plugin entry saved before plugins had a CakePHP version.
 */
@Tag("PluginConfig")
data class LegacyPluginConfig(

    @Property
    val pluginName: String = "",

    @Property
    val namespace: String = "",

    @Property
    val srcPath: String = "src",

    @Property
    val pluginPath: String = "",

    @Property
    val assetPath: String = "webroot",
) : StoredPluginConfig

/**
 * The name of this plugin in CakePHP's dot notation: the configured name or, for a CakePHP 3+
 * plugin saved without one, the last segment of its namespace, such as `MyPlugin` for
 * `\Vendor\MyPlugin`.
 */
fun PluginConfig.effectivePluginName(): String {
    if (pluginName.isNotEmpty() || this !is CakeThreeAndLaterPluginConfig) {
        return pluginName
    }
    // Backwards compat: derive from namespace
    val cleanNamespace = namespace.removePrefix("\\")
    return cleanNamespace.substringAfterLast("\\", cleanNamespace)
}

/**
 * A configured theme.
 */
@Tag("ThemeConfig")
data class ThemeConfig(
    @Property
    override val pluginPath: String = "",

    @Property
    override val assetPath: String = "webroot"
) : ThemeOrPluginConfig

fun defaultPluginConfig(): PluginConfig = CakeThreeAndLaterPluginConfig()

fun defaultThemeConfig(): ThemeConfig = ThemeConfig()

/**
 * The plugin that [pluginName] names in dot notation, such as `MyPlugin` in `MyPlugin.sidebar`, or
 * null when none is configured.
 */
fun Settings.findPluginConfigByName(pluginName: String): PluginConfig? =
    pluginConfigs.find { it.effectivePluginName() == pluginName }

/**
 * A name split at a prefix that names a configured plugin, such as `Plugin.rest`.
 */
data class PluginPrefix(val config: PluginConfig, val rest: String) {
    val pluginName: String get() = config.effectivePluginName()
}

/**
 * The plugin prefix of [name], when the part before its first dot names a configured plugin in
 * exact case: by its plugin name or, for a vendor-namespaced plugin, by its namespace written
 * with slashes. Any other dotted prefix is part of the name.
 */
fun Settings.pluginPrefixOf(name: String): PluginPrefix? {
    val dotIndex = name.indexOf('.')
    if (dotIndex <= 0) {
        return null
    }
    val prefix = name.substring(0, dotIndex)
    val config = findPluginConfigByName(prefix)
        ?: cakeThreeAndLaterPluginConfigs.takeIf { prefix.contains('/') }?.firstOrNull { config ->
            config.namespace.trim('\\').replace('\\', '/') == prefix
        }
        ?: return null
    return PluginPrefix(config, name.substring(dotIndex + 1))
}
