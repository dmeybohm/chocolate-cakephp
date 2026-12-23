package com.daveme.chocolateCakePHP

import com.daveme.chocolateCakePHP.cake.CakeThreeAndLaterClassConventions
import com.daveme.chocolateCakePHP.cake.CakeTwoClassConventions
import com.daveme.chocolateCakePHP.cake.ClassConventions
import com.daveme.chocolateCakePHP.cake.PluginEntry
import com.daveme.chocolateCakePHP.cake.ThemeEntry
import com.daveme.chocolateCakePHP.files.configuredDirectory
import com.daveme.chocolateCakePHP.files.findRelativeFile
import com.daveme.chocolateCakePHP.php.absoluteClassName
import com.intellij.openapi.Disposable
import com.intellij.openapi.components.*
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.util.ModificationTracker
import com.intellij.openapi.util.SimpleModificationTracker
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.util.xmlb.XmlSerializerUtil

@Service(Service.Level.PROJECT)
@State(
    name = "ChocolateCakePHPSettings",
    storages = [Storage( "ChocolateCakePHP.xml")]
)
class Settings(val project: Project) : PersistentStateComponent<SettingsState>, Disposable {

    private var state = SettingsState()

    /**
     * Changes whenever a settings state is loaded.
     */
    val modificationTracker: ModificationTracker get() = tracker

    private val tracker = SimpleModificationTracker()

    override fun dispose() {
        // nothing here, but maybe should keep track of things to dispose that use this?
    }

    val cakeTemplateExtension get(): String {
        return if (state.autoDetect && !state.cakeThreeOrLaterForceEnabled) {
            DEFAULT_CAKE_THREE_TEMPLATE_EXTENSION
        } else {
            state.cakeTemplateExtension
        }
    }

    val appDirectory get(): String {
        return if (state.autoDetect && !state.cakeThreeOrLaterForceEnabled)
            getAutoDetectedValues().appDirectory
        else
            state.appDirectory
    }

    val appNamespace get(): String {
        val namespace = if (state.autoDetect && !state.cakeThreeOrLaterForceEnabled)
            getAutoDetectedValues().namespace
        else
            state.appNamespace
        return namespace.absoluteClassName()
    }

    val composerJsonPath get() = state.composerJsonPath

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

    val autoDetect get() = state.autoDetect

    val cakeTwoAppDirectory get() = state.cakeTwoAppDirectory
    val cakeTwoTemplateExtension get() = state.cakeTwoTemplateExtension

    /**
     * The CakePHP 2 routing prefixes given in the settings.
     */
    val cakeTwoRoutingPrefixes: List<String>
        get() = state.cakeTwoRoutingPrefixes.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    val cakeTwoEnabled get() = cakeTwoForceEnabled ||
            (state.autoDetect && getAutoDetectedValues().cakeTwoPresent)
    val cakeTwoDetected get() = getAutoDetectedValues().cakeTwoPresent
    val cakeTwoForceEnabled get() = state.cakeTwoForceEnabled
    val cakeThreeOrLaterEnabled get() = cakeThreeOrLaterForceEnabled ||
            (state.autoDetect && getAutoDetectedValues().cakeThreeOrLaterPresent)

    /**
     * The class conventions of the enabled versions.
     */
    internal val classConventions: List<ClassConventions>
        get() = listOfNotNull(
            CakeTwoClassConventions.takeIf { cakeTwoEnabled },
            CakeThreeAndLaterClassConventions.takeIf { cakeThreeOrLaterEnabled },
        )

    val cakeThreeOrLaterDetected get() = getAutoDetectedValues().cakeThreeOrLaterPresent
    val cakeThreeOrLaterDetectedMajorVersion: Int?
        get() = if (state.autoDetect) getAutoDetectedValues().cakeThreeOrLaterMajorVersion else null

    /**
     * The CakePHP 3+ major version the project uses: the one composer.json allows when it is
     * auto-detected, and otherwise the configured one.
     */
    val cakeMajorVersion: Int get() = cakeThreeOrLaterDetectedMajorVersion ?: state.cakeMajorVersion
    val cakeThreeOrLaterForceEnabled get() = state.cakeThreeOrLaterForceEnabled

    private fun getAutoDetectedValues(): CakeAutoDetectedValues =
        project.getService(CakePhpAutoDetector::class.java).autoDetectedValues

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
    fun classifyLegacyPluginConfig(legacy: LegacyPluginConfig): PluginConfig? {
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

    val dataViewExtensions: List<String>
        get() {
            return state.dataViewExtensions
        }

    /**
     * The plugin configs of one stored list, with copies of what they were worked out from.
     */
    private class PluginConfigsMemo(
        val stored: List<StoredPluginConfig>,
        val namespaces: List<String>,
        val legacyInputs: Triple<String, Boolean, Boolean>?,
        val configs: List<PluginConfig>,
    )

    @Volatile
    private var pluginConfigsMemo: PluginConfigsMemo? = null

    // What classifyLegacyPluginConfig() reads beside the entry itself:
    private fun legacyInputs() = Triple(cakeTwoAppDirectory, cakeTwoEnabled, cakeThreeOrLaterEnabled)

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

    val themeConfigs: List<ThemeConfig>
        get() {
            return state.themeConfigs
        }

    val pluginAndThemeConfigs: Sequence<ThemeOrPluginConfig>
        get() {
            return themeConfigs.asSequence() +
                    pluginConfigs.asSequence()
        }

    val enabled: Boolean
        get() {
            return cakeThreeOrLaterEnabled || cakeTwoEnabled
        }

    override fun equals(other: Any?): Boolean {
        return if (other is Settings) {
            this.state == other.state
        } else {
            false
        }
    }

    override fun hashCode(): Int {
        return state.hashCode()
    }

    override fun getState(): SettingsState {
        return this.state
    }

    override fun loadState(newState: SettingsState) {
        XmlSerializerUtil.copyBean(newState, this.state)
        tracker.incModificationCount()
    }

    companion object {

        @JvmStatic
        fun getInstance(project: Project): Settings {
            return project.getService(Settings::class.java)
        }

        @JvmStatic
        fun getDefaults(project: Project): Settings {
            return Settings(project)
        }

        @JvmStatic
        fun fromSettings(settings: Settings): Settings {
            val newState = settings.state.copy()
            val newSettings = Settings(settings.project)
            newSettings.loadState(newState)
            return newSettings
        }

        @JvmStatic
        fun pluginConfigsFromEntryList(
            list: List<PluginEntry>
        ): List<PluginConfig> {
            return list.map { it.toPluginConfig() }
        }

        @JvmStatic
        fun themeConfigsFromEntryList(
            list: List<ThemeEntry>
        ): List<ThemeConfig> {
            return list.map { it.toThemeConfig() }
        }
    }

}
