package com.daveme.chocolateCakePHP

import com.intellij.util.xmlb.annotations.Property
import com.intellij.util.xmlb.annotations.Tag

fun defaultPluginConfig(): PluginConfig {
    return CakeThreeAndLaterPluginConfig()
}

fun defaultThemeConfig(): ThemeConfig {
    return ThemeConfig()
}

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
 * Returns the effective plugin name for this configuration.
 *
 * If pluginName is set, it is returned directly. Otherwise, for backwards
 * compatibility, a CakePHP 3+ plugin name is derived from the namespace by
 * taking the last segment (e.g., "\Vendor\MyPlugin" -> "MyPlugin").
 *
 * @return The plugin name to use for CakePHP dot notation lookups
 */
fun PluginConfig.effectivePluginName(): String {
    if (pluginName.isNotEmpty() || this !is CakeThreeAndLaterPluginConfig) {
        return pluginName
    }
    // Backwards compat: derive from namespace
    val cleanNamespace = namespace.removePrefix("\\")
    return cleanNamespace.substringAfterLast("\\", cleanNamespace)
}

@Tag("ThemeConfig")
data class ThemeConfig (
    @Property
    override val pluginPath: String = "",

    @Property
    override val assetPath: String = "webroot"
) : ThemeOrPluginConfig

/**
 * Finds a plugin configuration by its CakePHP plugin name.
 *
 * The plugin name is the identifier used in CakePHP dot notation
 * (e.g., "MyPlugin" in "$this->element('MyPlugin.sidebar')").
 *
 * @param pluginName The plugin name to search for
 * @return The matching PluginConfig, or null if not found
 */
fun Settings.findPluginConfigByName(pluginName: String): PluginConfig? {
    return pluginConfigs.find { it.effectivePluginName() == pluginName }
}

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
