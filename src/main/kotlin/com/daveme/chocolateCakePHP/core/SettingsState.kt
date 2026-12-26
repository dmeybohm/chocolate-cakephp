package com.daveme.chocolateCakePHP.core

import com.intellij.util.xmlb.annotations.OptionTag
import com.intellij.util.xmlb.annotations.XCollection

internal const val DEFAULT_NAMESPACE = "\\App"

internal const val DEFAULT_APP_DIR = "src"

internal const val DEFAULT_CAKE_THREE_TEMPLATE_EXTENSION = "ctp"

private const val DEFAULT_CAKE_THREE_OR_LATER_MAJOR_VERSION = 5

const val DEFAULT_COMPOSER_JSON_PATH = "composer.json"

/**
 * The settings as they are saved in the project's `ChocolateCakePHP.xml`.
 */
data class SettingsState(
    var composerJsonPath: String = DEFAULT_COMPOSER_JSON_PATH,
    var cakeTemplateExtension: String = DEFAULT_CAKE_THREE_TEMPLATE_EXTENSION,
    @OptionTag("appDirectory")
    var appDir: String = DEFAULT_APP_DIR,
    var appNamespace: String = DEFAULT_NAMESPACE,
    var pluginPath: String = "plugins",
    // These, appDir and cakeThreeOrLaterForceEnabled are saved under their old names:
    @OptionTag("cake2AppDirectory")
    var cakeTwoAppDir: String =  "app",
    @OptionTag("cake2TemplateExtension")
    var cakeTwoTemplateExtension: String = "ctp",
    /**
     * Routing prefixes beside the ones read from the app's config, comma separated.
     */
    @OptionTag("cake2RoutingPrefixes")
    var cakeTwoRoutingPrefixes: String = "",
    /**
     * Force enables CakePHP 2, whatever is detected. Saved under its old name.
     */
    @OptionTag("cake2Enabled")
    var cakeTwoForceEnabled: Boolean = false,
    /**
     * Auto-detects every CakePHP version from composer.json. Saved under its old name, from when it
     * only auto-detected CakePHP 3+.
     */
    @OptionTag("cake3Enabled")
    var autoDetect: Boolean = true,
    @OptionTag("cake3ForceEnabled")
    var cakeThreeOrLaterForceEnabled: Boolean = false,
    /**
     * The CakePHP 3+ major version to assume when composer.json does not give one.
     */
    var cakeMajorVersion: Int = DEFAULT_CAKE_THREE_OR_LATER_MAJOR_VERSION,

    /**
     * The namespaces of plugins saved before [pluginConfigs] replaced this list.
     */
    var pluginNamespaces: List<String> = listOf(),

    var dataViewExtensions: List<String> = arrayListOf("json", "xml"),

    @XCollection(elementTypes = [
        CakeTwoPluginConfig::class,
        CakeThreeOrLaterPluginConfig::class,
        LegacyPluginConfig::class,
    ])
    var pluginConfigs: List<StoredPluginConfig> = listOf(),

    @XCollection
    var themeConfigs: List<ThemeConfig> = listOf(),
)
