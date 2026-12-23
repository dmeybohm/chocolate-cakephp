package com.daveme.chocolateCakePHP

import com.daveme.chocolateCakePHP.cake.CakeThreeAndLaterClassConventions
import com.daveme.chocolateCakePHP.cake.CakeTwoClassConventions
import com.daveme.chocolateCakePHP.cake.ClassConventions
import com.daveme.chocolateCakePHP.cake.PluginEntry
import com.daveme.chocolateCakePHP.cake.ThemeEntry
import com.daveme.chocolateCakePHP.composer.parseComposerJson
import com.daveme.chocolateCakePHP.files.configuredDirectory
import com.daveme.chocolateCakePHP.files.findRelativeFile
import com.daveme.chocolateCakePHP.index.CakePhpFilesModificationTracker
import com.daveme.chocolateCakePHP.php.absoluteClassName
import com.intellij.openapi.Disposable
import com.intellij.openapi.components.*
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.util.ModificationTracker
import com.intellij.openapi.util.SimpleModificationTracker
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import com.intellij.util.xmlb.XmlSerializerUtil
import com.intellij.util.xmlb.annotations.OptionTag
import com.intellij.util.xmlb.annotations.Property
import com.intellij.util.xmlb.annotations.Tag
import com.intellij.util.xmlb.annotations.XCollection
import java.nio.charset.StandardCharsets

private const val DEFAULT_NAMESPACE = "\\App"

private const val DEFAULT_APP_DIRECTORY = "src"

private const val DEFAULT_CAKE_THREE_TEMPLATE_EXTENSION = "ctp"

private const val DEFAULT_CAKE_THREE_OR_LATER_MAJOR_VERSION = 5

const val DEFAULT_COMPOSER_JSON_PATH = "composer.json"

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

data class SettingsState(
    var composerJsonPath: String = DEFAULT_COMPOSER_JSON_PATH,
    var cakeTemplateExtension: String = DEFAULT_CAKE_THREE_TEMPLATE_EXTENSION,
    var appDirectory: String = DEFAULT_APP_DIRECTORY,
    var appNamespace: String = DEFAULT_NAMESPACE,
    var pluginPath: String = "plugins",
    // These and cakeThreeOrLaterForceEnabled are saved under their old names:
    @OptionTag("cake2AppDirectory")
    var cakeTwoAppDirectory: String =  "app",
    @OptionTag("cake2TemplateExtension")
    var cakeTwoTemplateExtension: String = "ctp",
    // Routing prefixes beside the ones read from the app's config, comma separated:
    @OptionTag("cake2RoutingPrefixes")
    var cakeTwoRoutingPrefixes: String = "",
    // Force enables CakePHP 2, whatever is detected. Saved under its old name:
    @OptionTag("cake2Enabled")
    var cakeTwoForceEnabled: Boolean = false,
    // Auto-detects every CakePHP version from composer.json. Saved under its
    // old name, from when it only auto-detected CakePHP 3+:
    @OptionTag("cake3Enabled")
    var autoDetect: Boolean = true,
    @OptionTag("cake3ForceEnabled")
    var cakeThreeOrLaterForceEnabled: Boolean = false,
    // The CakePHP 3+ major version to assume when composer.json does not give one:
    var cakeMajorVersion: Int = DEFAULT_CAKE_THREE_OR_LATER_MAJOR_VERSION,

    // deprecated: superseded by pluginConfigs
    var pluginNamespaces: List<String> = listOf(),

    var dataViewExtensions: List<String> = arrayListOf("json", "xml"),

    @XCollection(elementTypes = [
        CakeTwoPluginConfig::class,
        CakeThreeAndLaterPluginConfig::class,
        LegacyPluginConfig::class,
    ])
    var pluginConfigs: List<StoredPluginConfig> = listOf(),

    @XCollection
    var themeConfigs: List<ThemeConfig> = listOf(),
)

// For accessibility from Java, which doesn't support copy() with default args:
fun copySettingsState(state: SettingsState): SettingsState = state.copy()

data class CakeAutoDetectedValues(
    val cakeTwoPresent: Boolean = false,
    val cakeThreeOrLaterPresent: Boolean = false,
    // The highest CakePHP 3+ major version composer.json allows, or null when its constraint
    // has no upper bound:
    val cakeThreeOrLaterMajorVersion: Int? = null,
    val namespace: String = DEFAULT_NAMESPACE,
    val appDirectory: String = DEFAULT_APP_DIRECTORY,
)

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

@Service(Service.Level.PROJECT)
class CakePhpAutoDetector(val project: Project)
{
    val autoDetectedValues: CakeAutoDetectedValues
        get() = CachedValuesManager.getManager(project).getCachedValue(project) {
            val result = autodetectCakePhp()
            val tracker = project.getService(CakePhpFilesModificationTracker::class.java)
            val settingsTracker = Settings.getInstance(project).modificationTracker
            CachedValueProvider.Result.create(result, tracker, settingsTracker)
        }

    private fun autodetectCakePhp(): CakeAutoDetectedValues {
        val composerJson = Settings.getInstance(project).composerJsonFile
            ?: return CakeAutoDetectedValues()
        val rootDir = composerJson.parent ?: return CakeAutoDetectedValues()

        val composerContents = try {
            String(composerJson.contentsToByteArray(), StandardCharsets.UTF_8)
        } catch (e: Exception) {
            return CakeAutoDetectedValues()
        }

        val namespace = checkNamespaceInAppConfig(rootDir)

        val composerInfo = parseComposerJson(composerContents, namespace)

        val majorVersions = composerInfo.cakePhpMajorVersions

        return CakeAutoDetectedValues(
            cakeTwoPresent = majorVersions?.contains(2) == true,
            // An alternative with no version, such as a branch, is taken as CakePHP 3+:
            cakeThreeOrLaterPresent = majorVersions != null &&
                    (composerInfo.cakePhpUnversionedAlternative || majorVersions.any { it >= 3 }),
            cakeThreeOrLaterMajorVersion = composerInfo.cakePhpSpecificMajorVersion?.takeIf { it >= 3 },
            namespace = namespace,
            appDirectory = composerInfo.appDirectory ?: DEFAULT_APP_DIRECTORY,
        )
    }

    private fun checkNamespaceInAppConfig(rootDir: VirtualFile): String {
        val appConfig = rootDir.findFileByRelativePath("config/app.php") ?: return DEFAULT_NAMESPACE

        val contents = try {
            String(appConfig.contentsToByteArray(), StandardCharsets.UTF_8)
        } catch (e: Exception) {
            return DEFAULT_NAMESPACE
        }

        // More robust quote handling:
        val regex = Regex("""^\s*['"]namespace['"]\s*=>\s*(['"])(.*?)\1\s*,\s*$""")
        contents.lineSequence().forEach { line ->
            regex.find(line)?.groupValues?.getOrNull(2)?.let { raw ->
                return raw.replace("\\\\", "\\")
            }
        }
        return DEFAULT_NAMESPACE
    }
}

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

