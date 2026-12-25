package com.daveme.chocolateCakePHP.core

import com.intellij.openapi.Disposable
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.util.ModificationTracker
import com.intellij.openapi.util.SimpleModificationTracker
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.util.xmlb.XmlSerializerUtil

/**
 * The settings of the plugin for a project: the saved ones, and what is detected where auto-detection
 * is on.
 */
@Service(Service.Level.PROJECT)
@State(
    name = "ChocolateCakePHPSettings",
    storages = [Storage("ChocolateCakePHP.xml")]
)
class Settings(val project: Project) : PersistentStateComponent<SettingsState>, Disposable {

    private var state = SettingsState()

    /**
     * Changes whenever a settings state is loaded.
     */
    val modificationTracker: ModificationTracker get() = tracker

    private val tracker = SimpleModificationTracker()

    override fun dispose() {
    }

    val enabled: Boolean get() = cakeThreeOrLaterEnabled || cakeTwoEnabled

    val autoDetect: Boolean get() = state.autoDetect

    val cakeTwoEnabled: Boolean
        get() = cakeTwoForceEnabled || (state.autoDetect && autoDetectedValues().cakeTwoPresent)

    val cakeTwoDetected: Boolean get() = autoDetectedValues().cakeTwoPresent

    val cakeTwoForceEnabled: Boolean get() = state.cakeTwoForceEnabled

    val cakeThreeOrLaterEnabled: Boolean
        get() = cakeThreeOrLaterForceEnabled || (state.autoDetect && autoDetectedValues().cakeThreeOrLaterPresent)

    val cakeThreeOrLaterDetected: Boolean get() = autoDetectedValues().cakeThreeOrLaterPresent

    val cakeThreeOrLaterForceEnabled: Boolean get() = state.cakeThreeOrLaterForceEnabled

    val cakeThreeOrLaterDetectedMajorVersion: Int?
        get() = if (state.autoDetect) autoDetectedValues().cakeThreeOrLaterMajorVersion else null

    /**
     * The CakePHP 3+ major version the project uses: the one composer.json allows when it is
     * auto-detected, and otherwise the configured one.
     */
    val cakeMajorVersion: Int get() = cakeThreeOrLaterDetectedMajorVersion ?: state.cakeMajorVersion

    private fun autoDetectedValues(): CakeAutoDetectedValues =
        project.getService(CakePhpAutoDetector::class.java).autoDetectedValues

    val composerJsonPath: String get() = state.composerJsonPath

    /**
     * The configured composer.json, if it exists.
     */
    val composerJsonFile: VirtualFile?
        get() {
            val projectDir = project.guessProjectDir() ?: return null
            return findRelativeFile(projectDir, composerJsonPath)?.takeIf { !it.isDirectory }
        }

    /**
     * The directory of the CakePHP application, which configured paths are relative to: the
     * directory of the configured composer.json, or the project directory when it is missing.
     */
    val rootDirectory: VirtualFile?
        get() = composerJsonFile?.parent ?: project.guessProjectDir()

    /**
     * The directory a configured path names under [rootDirectory].
     */
    fun configuredDirectory(path: String): VirtualFile? =
        configuredDirectory(rootDirectory, path)

    // Force enabling CakePHP 3+ takes the app's directory, namespace and extension from the settings:
    private val usesDetectedApp: Boolean get() = state.autoDetect && !state.cakeThreeOrLaterForceEnabled

    val appDirectory: String
        get() = if (usesDetectedApp) autoDetectedValues().appDirectory else state.appDirectory

    val appNamespace: String
        get() = (if (usesDetectedApp) autoDetectedValues().namespace else state.appNamespace).absoluteClassName()

    val cakeTemplateExtension: String
        get() = if (usesDetectedApp) DEFAULT_CAKE_THREE_TEMPLATE_EXTENSION else state.cakeTemplateExtension

    val cakeTwoAppDirectory: String get() = state.cakeTwoAppDirectory

    val cakeTwoTemplateExtension: String get() = state.cakeTwoTemplateExtension

    /**
     * The CakePHP 2 routing prefixes given in the settings.
     */
    val cakeTwoRoutingPrefixes: List<String>
        get() = state.cakeTwoRoutingPrefixes.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    /**
     * The settings that decide which CakePHP version a legacy plugin entry is for.
     */
    private data class LegacyInputs(
        val cakeTwoAppDirectory: String,
        val cakeTwoEnabled: Boolean,
        val cakeThreeOrLaterEnabled: Boolean,
    )

    /**
     * The plugin configs of one stored list, with copies of what they were worked out from.
     */
    private class PluginConfigsMemo(
        val stored: List<StoredPluginConfig>,
        val namespaces: List<String>,
        val legacyInputs: LegacyInputs?,
        val configs: List<PluginConfig>,
    )

    @Volatile
    private var pluginConfigsMemo: PluginConfigsMemo? = null

    private fun legacyInputs(): LegacyInputs =
        LegacyInputs(cakeTwoAppDirectory, cakeTwoEnabled, cakeThreeOrLaterEnabled)

    val pluginConfigs: List<PluginConfig>
        get() {
            val stored = state.pluginConfigs
            val namespaces = state.pluginNamespaces
            val memo = pluginConfigsMemo
            if (memo != null && memo.stored == stored && memo.namespaces == namespaces &&
                (memo.legacyInputs == null || memo.legacyInputs == legacyInputs())
            ) {
                return memo.configs
            }
            val legacyInputs = if (stored.any { it is LegacyPluginConfig }) legacyInputs() else null
            val pluginConfigs = stored.mapNotNull {
                when (it) {
                    is PluginConfig -> it
                    is LegacyPluginConfig -> classifyLegacyPluginConfig(it)
                }
            }
            val configs = if (namespaces.isEmpty()) {
                pluginConfigs
            } else {
                synthesizePluginEntries(namespaces, pluginConfigs)
            }
            pluginConfigsMemo = PluginConfigsMemo(stored.toList(), namespaces.toList(), legacyInputs, configs)
            return configs
        }

    val cakeThreeAndLaterPluginConfigs: List<CakeThreeAndLaterPluginConfig>
        get() = pluginConfigs.filterIsInstance<CakeThreeAndLaterPluginConfig>()

    val themeConfigs: List<ThemeConfig> get() = state.themeConfigs

    val pluginAndThemeConfigs: Sequence<ThemeOrPluginConfig>
        get() = themeConfigs.asSequence() + pluginConfigs.asSequence()

    private fun synthesizePluginEntries(
        pluginNamespaces: List<String>,
        pluginConfigs: List<PluginConfig>
    ): List<PluginConfig> {
        val result = pluginConfigs.toMutableList()
        for (pluginNamespace in pluginNamespaces) {
            if (pluginConfigs.none { it is CakeThreeAndLaterPluginConfig && it.namespace == pluginNamespace }) {
                result += CakeThreeAndLaterPluginConfig(
                    namespace = pluginNamespace,
                    pluginPath = ""
                )
            }
        }
        return result
    }

    /**
     * Whether a plugin at [pluginPath] with no namespace is taken as a CakePHP 2 plugin.
     */
    fun pluginPathIsCakeTwo(pluginPath: String): Boolean =
        pluginPath.startsWith(cakeTwoAppDirectory.trimEnd('/') + "/") ||
            (cakeTwoEnabled && !cakeThreeOrLaterEnabled)

    /**
     * The typed plugin config a legacy entry stands for, or null if it identifies nothing.
     */
    private fun classifyLegacyPluginConfig(legacy: LegacyPluginConfig): PluginConfig? {
        val hasNamespace = legacy.namespace.isNotBlank() && legacy.namespace != "\\"
        if (hasNamespace || !pluginPathIsCakeTwo(legacy.pluginPath)) {
            return CakeThreeAndLaterPluginConfig(
                pluginName = legacy.pluginName,
                namespace = legacy.namespace,
                srcPath = legacy.srcPath,
                pluginPath = legacy.pluginPath,
                assetPath = legacy.assetPath,
            )
        }
        val pluginName = legacy.pluginName.ifBlank {
            legacy.pluginPath.trimEnd('/').substringAfterLast('/')
        }
        if (pluginName.isBlank()) {
            return null
        }
        return CakeTwoPluginConfig(
            pluginName = pluginName,
            pluginPath = legacy.pluginPath,
            assetPath = legacy.assetPath,
        )
    }

    val dataViewExtensions: List<String> get() = state.dataViewExtensions

    override fun equals(other: Any?): Boolean =
        if (other is Settings) {
            this.state == other.state
        } else {
            false
        }

    override fun hashCode(): Int = state.hashCode()

    override fun getState(): SettingsState = this.state

    override fun loadState(newState: SettingsState) {
        XmlSerializerUtil.copyBean(newState, this.state)
        tracker.incModificationCount()
    }

    companion object {

        @JvmStatic
        fun getInstance(project: Project): Settings = project.getService(Settings::class.java)

        @JvmStatic
        fun getDefaults(project: Project): Settings = Settings(project)

        @JvmStatic
        fun fromSettings(settings: Settings): Settings {
            val newState = settings.state.copy()
            val newSettings = Settings(settings.project)
            newSettings.loadState(newState)
            return newSettings
        }
    }
}
