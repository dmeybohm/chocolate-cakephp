package com.daveme.chocolateCakePHP.test.core

import com.daveme.chocolateCakePHP.core.CakeAutoDetectedValues
import com.daveme.chocolateCakePHP.core.CakePhpAutoDetector
import com.daveme.chocolateCakePHP.core.CakeThreeOrLaterPluginConfig
import com.daveme.chocolateCakePHP.core.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.core.LegacyPluginConfig
import com.daveme.chocolateCakePHP.core.PluginConfig
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.SettingsState
import com.daveme.chocolateCakePHP.core.StoredPluginConfig
import com.daveme.chocolateCakePHP.core.effectivePluginName
import com.daveme.chocolateCakePHP.core.findPluginConfigByName
import com.intellij.openapi.application.WriteAction
import com.intellij.openapi.project.DumbServiceImpl
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.HeavyPlatformTestCase

private const val CAKE_REQUIRE = "\"cakephp/cakephp\": \"^5.0\""
private const val APP_PSR4 = "\"App\\\\\": \"src/\""

// Extend from HeavyPlatformTestCase for the per-project settings autodetection state:
class SettingsTest() : HeavyPlatformTestCase() {

    fun `test default constructed settings equals defaults property`() {
        val settings = Settings(project)
        val defaults = Settings.getDefaults(project)
        assertEquals(settings, defaults)
        assertEquals(settings.state, defaults.state)
    }

    fun `test getting settings service`() {
        assertNotNull(Settings.getInstance(this.project))
    }

    fun `test settings when indexed are the settings of the project`() {
        assertSame(Settings.getInstance(project), Settings.whenIndexed(project))
    }

    fun `test settings when indexed are null in dumb mode`() {
        DumbServiceImpl.getInstance(project).runInDumbMode {
            assertNull(Settings.whenIndexed(project))
        }
        assertNotNull(Settings.whenIndexed(project))
    }

    // ========== Auto-detection helpers ==========

    private fun composerJson(require: String = CAKE_REQUIRE, psr4: String = APP_PSR4) = """
        {
            "require": {
                $require
            },
            "autoload": {
                "psr-4": {
                    $psr4
                }
            }
        }
        """.trimIndent()

    /**
     * Write a file under the project base directory, creating parent
     * directories as needed. VFS events fire synchronously inside the write
     * action, so the detection cache is already invalidated when this returns.
     */
    private fun writeProjectFile(relativePath: String, content: String): VirtualFile =
        WriteAction.computeAndWait<VirtualFile, RuntimeException> {
            val baseDir = orCreateProjectBaseDir
            val parentPath = relativePath.substringBeforeLast('/', "")
            val parent = if (parentPath.isEmpty()) {
                baseDir
            } else {
                VfsUtil.createDirectoryIfMissing(baseDir, parentPath)!!
            }
            val file = parent.findOrCreateChildData(this, relativePath.substringAfterLast('/'))
            file.setBinaryContent(content.toByteArray())
            file
        }

    private fun deleteProjectFile(file: VirtualFile) =
        WriteAction.runAndWait<RuntimeException> { file.delete(this) }

    private fun detected(): CakeAutoDetectedValues =
        project.getService(CakePhpAutoDetector::class.java).autoDetectedValues

    /**
     * The modification tracker that invalidates the detection cache subscribes
     * to VFS events when it is first created, and it is created lazily by the
     * first detection. Run one detection before writing any files so the
     * tracker exists to see the writes.
     */
    private fun primeDetector() {
        assertFalse(detected().cakeThreeOrLaterPresent)
    }

    private fun setComposerJsonPath(path: String) {
        val settings = Settings.getInstance(project)
        settings.loadState(settings.state.copy(composerJsonPath = path))
    }

    // ========== Root directory tests ==========

    fun `test root directory is the directory of the configured composer json`() {
        val composerJson = writeProjectFile("app/composer.json", composerJson())
        setComposerJsonPath("app/composer.json")
        assertEquals(composerJson.parent, Settings.getInstance(project).rootDirectory)
    }

    fun `test root directory is the project directory when the configured composer json is missing`() {
        writeProjectFile("composer.json", composerJson())
        setComposerJsonPath("app/composer.json")
        assertEquals(orCreateProjectBaseDir, Settings.getInstance(project).rootDirectory)
    }

    // ========== Auto-detection tests ==========

    fun `test autodetect works when composer json is not present`() {
        assertFalse(Settings.getInstance(project).cakeThreeOrLaterEnabled)
    }

    fun `test autodetect cache invalidates when composer json is created`() {
        val settings = Settings.getInstance(project)
        assertFalse(settings.cakeThreeOrLaterEnabled)
        primeDetector()

        writeProjectFile("composer.json", composerJson())

        val values = detected()
        assertTrue("CakePHP should be detected after composer.json creation", values.cakeThreeOrLaterPresent)
        assertEquals("src", values.appDirectory)
        assertTrue(settings.cakeThreeOrLaterEnabled)
    }

    fun `test half-typed composer json keeps detection`() {
        primeDetector()
        writeProjectFile("composer.json", composerJson())
        assertTrue(detected().cakeThreeOrLaterPresent)

        // A new package entry saved before its version is typed.
        writeProjectFile("composer.json", composerJson(require = """
            "php": ">=8.1",
            $CAKE_REQUIRE,
            "cakephp/migrations":
        """.trimIndent()))
        val halfTyped = detected()
        assertTrue("Detection must survive a half-typed composer.json", halfTyped.cakeThreeOrLaterPresent)
        assertEquals("src", halfTyped.appDirectory)

        writeProjectFile("composer.json", composerJson())
        assertTrue(detected().cakeThreeOrLaterPresent)
    }

    fun `test removing cakephp from composer json disables detection`() {
        primeDetector()
        writeProjectFile("composer.json", composerJson())
        assertTrue(detected().cakeThreeOrLaterPresent)

        writeProjectFile("composer.json", composerJson(require = "\"laravel/framework\": \"^10\""))
        assertFalse(detected().cakeThreeOrLaterPresent)
    }

    fun `test app directory follows psr-4 change`() {
        primeDetector()
        writeProjectFile("composer.json", composerJson())
        assertEquals("src", detected().appDirectory)

        writeProjectFile("composer.json", composerJson(psr4 = "\"App\\\\\": \"application/\""))
        assertEquals("application", detected().appDirectory)
    }

    fun `test deleting composer json disables detection`() {
        primeDetector()
        val file = writeProjectFile("composer.json", composerJson())
        assertTrue(detected().cakeThreeOrLaterPresent)

        deleteProjectFile(file)
        val values = detected()
        assertFalse(values.cakeThreeOrLaterPresent)
        assertEquals("src", values.appDirectory)
    }

    fun `test namespace is read from config app php`() {
        primeDetector()
        writeProjectFile("composer.json", composerJson(psr4 = "\"Acme\\\\Shop\\\\\": \"apps/shop/\""))
        writeProjectFile("config/app.php", """
            <?php
            return [
                'debug' => true,
                'namespace' => 'Acme\\Shop',
            ];
        """.trimIndent())

        val values = detected()
        assertEquals("Acme\\Shop", values.namespace)
        assertEquals("apps/shop", values.appDirectory)
        assertEquals("\\Acme\\Shop", Settings.getInstance(project).appNamespace)

        // A namespace change is picked up, and the psr-4 lookup follows it.
        writeProjectFile("config/app.php", """
            <?php
            return [
                'namespace' => 'Other',
            ];
        """.trimIndent())
        val changed = detected()
        assertEquals("Other", changed.namespace)
        assertEquals("src", changed.appDirectory)
    }

    fun `test settings getters reflect detection unless forced`() {
        val settings = Settings.getInstance(project)
        primeDetector()
        writeProjectFile("composer.json", composerJson(psr4 = "\"App\\\\\": \"application/\""))

        assertTrue(settings.cakeThreeOrLaterEnabled)
        assertEquals("application", settings.appDirectory)
        assertEquals("\\App", settings.appNamespace)

        val forced = Settings.getDefaults(project).state.copy()
        forced.cakeThreeOrLaterForceEnabled = true
        forced.appDirectory = "forced"
        settings.loadState(forced)
        assertTrue(settings.cakeThreeOrLaterEnabled)
        assertEquals("forced", settings.appDirectory)

        settings.loadState(Settings.getDefaults(project).state.copy())
    }

    fun `test renaming a file to composer json triggers detection`() {
        primeDetector()
        val file = writeProjectFile("composer.json.txt", composerJson())
        assertFalse(detected().cakeThreeOrLaterPresent)

        WriteAction.runAndWait<RuntimeException> { file.rename(this, "composer.json") }
        assertTrue(detected().cakeThreeOrLaterPresent)
    }

    // ========== Version-aware detection tests ==========

    private fun detectedFor(constraint: String): CakeAutoDetectedValues {
        primeDetector()
        writeProjectFile("composer.json", composerJson(require = "\"cakephp/cakephp\": \"$constraint\""))
        return detected()
    }

    fun `test cakephp 2 constraint detects only cakephp 2`() {
        val values = detectedFor("2.10.*")
        assertTrue(values.cakeTwoPresent)
        assertFalse(values.cakeThreeOrLaterPresent)
    }

    fun `test cakephp 4 constraint detects only cakephp 3 or later`() {
        val values = detectedFor("^4.4")
        assertFalse(values.cakeTwoPresent)
        assertTrue(values.cakeThreeOrLaterPresent)
    }

    fun `test constraint allowing cakephp 2 and 3 detects both`() {
        val values = detectedFor("^2.10 || ^3.0")
        assertTrue(values.cakeTwoPresent)
        assertTrue(values.cakeThreeOrLaterPresent)
    }

    fun `test branch constraint detects only cakephp 3 or later`() {
        val values = detectedFor("dev-master")
        assertFalse(values.cakeTwoPresent)
        assertTrue(values.cakeThreeOrLaterPresent)
    }

    fun `test branch alternative alongside cakephp 2 detects both`() {
        val values = detectedFor("dev-master || ^2.10")
        assertTrue(values.cakeTwoPresent)
        assertTrue(values.cakeThreeOrLaterPresent)
    }

    fun `test cakephp 2 enabled follows detection unless auto-detect is off`() {
        val settings = Settings.getInstance(project)
        assertFalse(settings.cakeTwoEnabled)
        detectedFor("2.10.*")
        assertTrue(settings.cakeTwoEnabled)
        assertFalse(settings.cakeThreeOrLaterEnabled)

        val noAutoDetect = Settings.getDefaults(project).state.copy()
        noAutoDetect.autoDetect = false
        settings.loadState(noAutoDetect)
        assertFalse(settings.cakeTwoEnabled)

        settings.loadState(Settings.getDefaults(project).state.copy())
    }

    fun `test detected values do not depend on the enable flags`() {
        val settings = Settings.getInstance(project)
        assertFalse(settings.cakeTwoDetected)
        assertFalse(settings.cakeThreeOrLaterDetected)

        val noAutoDetect = Settings.getDefaults(project).state.copy()
        noAutoDetect.autoDetect = false
        settings.loadState(noAutoDetect)
        detectedFor("^2.10 || ^3.0")
        assertTrue(settings.cakeTwoDetected)
        assertTrue(settings.cakeThreeOrLaterDetected)
        assertFalse(settings.cakeTwoEnabled)
        assertFalse(settings.cakeThreeOrLaterEnabled)
    }

    fun `test cakephp 2 force enable works without composer json`() {
        val settings = Settings.getInstance(project)
        val forced = Settings.getDefaults(project).state.copy()
        forced.cakeTwoForceEnabled = true
        forced.autoDetect = false
        settings.loadState(forced)
        assertTrue(settings.cakeTwoEnabled)
        assertTrue(settings.cakeTwoForceEnabled)

        settings.loadState(Settings.getDefaults(project).state.copy())
    }

    fun `test auto-detect off disables both versions`() {
        val settings = Settings.getInstance(project)
        val noAutoDetect = Settings.getDefaults(project).state.copy()
        noAutoDetect.autoDetect = false
        settings.loadState(noAutoDetect)
        detectedFor("^2.0 || ^3.0")
        assertFalse(settings.cakeTwoEnabled)
        assertFalse(settings.cakeThreeOrLaterEnabled)

        settings.loadState(Settings.getDefaults(project).state.copy())
    }

    // ========== effectivePluginName() Tests ==========

    fun `test effectivePluginName returns pluginName when set`() {
        val config = CakeThreeOrLaterPluginConfig(pluginName = "MyPlugin", namespace = "\\Vendor\\SomethingElse")
        assertEquals("MyPlugin", config.effectivePluginName())
    }

    fun `test effectivePluginName derives from namespace when pluginName is empty`() {
        val config = CakeThreeOrLaterPluginConfig(namespace = "\\Vendor\\MyPlugin")
        assertEquals("MyPlugin", config.effectivePluginName())
    }

    fun `test effectivePluginName handles namespace without backslash prefix`() {
        val config = CakeThreeOrLaterPluginConfig(namespace = "Vendor\\MyPlugin")
        assertEquals("MyPlugin", config.effectivePluginName())
    }

    fun `test effectivePluginName handles simple namespace`() {
        val config = CakeThreeOrLaterPluginConfig(namespace = "MyPlugin")
        assertEquals("MyPlugin", config.effectivePluginName())
    }

    fun `test effectivePluginName handles empty namespace`() {
        val config = CakeThreeOrLaterPluginConfig(namespace = "")
        assertEquals("", config.effectivePluginName())
    }

    // ========== Legacy plugin entry classification ==========

    private fun loadedWith(configure: (SettingsState) -> Unit): Settings {
        val settings = Settings.getInstance(project)
        val state = Settings.getDefaults(project).state.copy()
        configure(state)
        settings.loadState(state)
        return settings
    }

    fun `test legacy entry with a namespace is cakephp 3 whatever its path`() {
        val settings = loadedWith {
            it.cakeTwoForceEnabled = true
            it.pluginConfigs = listOf(LegacyPluginConfig(namespace = "\\Foo", pluginPath = "app/Plugin/Foo"))
        }
        assertEquals(
            listOf(CakeThreeOrLaterPluginConfig(namespace = "\\Foo", pluginPath = "app/Plugin/Foo")),
            settings.pluginConfigs,
        )
    }

    fun `test legacy entry under the cakephp 2 app directory is cakephp 2 named from its path`() {
        val settings = loadedWith {
            it.pluginConfigs = listOf(LegacyPluginConfig(namespace = "\\", pluginPath = "app/Plugin/DebugKit/"))
        }
        val expected = CakeTwoPluginConfig(pluginName = "DebugKit", pluginPath = "app/Plugin/DebugKit/")
        assertEquals(listOf(expected), settings.pluginConfigs)
        assertEquals(expected, settings.findPluginConfigByName("DebugKit"))
    }

    fun `test legacy entry follows a custom cakephp 2 app directory`() {
        val settings = loadedWith {
            it.cakeTwoAppDirectory = "legacy"
            it.pluginConfigs = listOf(
                LegacyPluginConfig(pluginName = "Blog", pluginPath = "legacy/Plugin/Blog"),
                LegacyPluginConfig(pluginName = "Other", pluginPath = "app/Plugin/Other"),
            )
        }
        assertEquals(
            listOf(
                CakeTwoPluginConfig(pluginName = "Blog", pluginPath = "legacy/Plugin/Blog"),
                CakeThreeOrLaterPluginConfig(pluginName = "Other", pluginPath = "app/Plugin/Other"),
            ),
            settings.pluginConfigs,
        )
    }

    fun `test legacy entry without a namespace is cakephp 2 when only cakephp 2 is enabled`() {
        val settings = loadedWith {
            it.cakeTwoForceEnabled = true
            it.pluginConfigs = listOf(LegacyPluginConfig(pluginPath = "plugins/Foo"))
        }
        assertEquals(listOf(CakeTwoPluginConfig(pluginName = "Foo", pluginPath = "plugins/Foo")), settings.pluginConfigs)
    }

    fun `test legacy entry without a namespace is cakephp 3 otherwise`() {
        val settings = loadedWith {
            it.cakeTwoForceEnabled = true
            it.cakeThreeOrLaterForceEnabled = true
            it.pluginConfigs = listOf(LegacyPluginConfig(pluginPath = "plugins/Foo"))
        }
        assertEquals(listOf(CakeThreeOrLaterPluginConfig(pluginPath = "plugins/Foo")), settings.pluginConfigs)
    }

    fun `test cakephp 2 legacy entry with no name and no path is dropped`() {
        val settings = loadedWith {
            it.cakeTwoForceEnabled = true
            it.pluginConfigs = listOf(LegacyPluginConfig())
        }
        assertEquals(listOf<PluginConfig>(), settings.pluginConfigs)
    }

    fun `test cakephp 2 configs survive a merge with deprecated namespaces`() {
        val settings = loadedWith {
            it.pluginNamespaces = listOf("\\Blog", "\\Shop")
            it.pluginConfigs = listOf(
                CakeTwoPluginConfig(pluginName = "DebugKit", pluginPath = "app/Plugin/DebugKit"),
                CakeTwoPluginConfig(pluginName = "Search", pluginPath = "app/Plugin/Search"),
                CakeThreeOrLaterPluginConfig(namespace = "\\Blog", pluginPath = "plugins/Blog"),
            )
        }
        assertEquals(
            listOf(
                CakeTwoPluginConfig(pluginName = "DebugKit", pluginPath = "app/Plugin/DebugKit"),
                CakeTwoPluginConfig(pluginName = "Search", pluginPath = "app/Plugin/Search"),
                CakeThreeOrLaterPluginConfig(namespace = "\\Blog", pluginPath = "plugins/Blog"),
                CakeThreeOrLaterPluginConfig(namespace = "\\Shop", pluginPath = ""),
            ),
            settings.pluginConfigs,
        )
    }

    fun `test pluginConfigs follows a stored list edited in place`() {
        val settings = Settings.getInstance(project)
        val stored = mutableListOf<StoredPluginConfig>(CakeThreeOrLaterPluginConfig(pluginName = "Blog", pluginPath = "plugins/Blog"))
        settings.state.pluginConfigs = stored
        assertEquals(listOf("Blog"), settings.pluginConfigs.map { it.pluginName })

        stored += CakeThreeOrLaterPluginConfig(pluginName = "Shop", pluginPath = "plugins/Shop")
        assertEquals(listOf("Blog", "Shop"), settings.pluginConfigs.map { it.pluginName })
    }

    fun `test pluginConfigs follows legacy namespaces edited in place`() {
        val settings = Settings.getInstance(project)
        val namespaces = mutableListOf("\\Blog")
        settings.state.pluginNamespaces = namespaces
        assertEquals(listOf("\\Blog"), settings.cakeThreeOrLaterPluginConfigs.map { it.namespace })

        namespaces += "\\Shop"
        assertEquals(listOf("\\Blog", "\\Shop"), settings.cakeThreeOrLaterPluginConfigs.map { it.namespace })
    }

    // ========== findPluginConfigByName() Tests ==========

    fun `test findPluginConfigByName finds by pluginName`() {
        val settings = Settings.getInstance(project)
        settings.state.pluginConfigs = listOf(
            CakeThreeOrLaterPluginConfig(pluginName = "Blog", namespace = "\\Vendor\\BlogPlugin", pluginPath = "plugins/Blog")
        )

        val result = settings.findPluginConfigByName("Blog")
        assertNotNull(result)
        assertEquals("Blog", result!!.pluginName)
        assertEquals("plugins/Blog", result.pluginPath)
    }

    fun `test findPluginConfigByName backwards compat derives from namespace`() {
        val settings = Settings.getInstance(project)
        settings.state.pluginConfigs = listOf(
            CakeThreeOrLaterPluginConfig(namespace = "\\Vendor\\MyPlugin", pluginPath = "plugins/MyPlugin")
        )

        // Should find by deriving plugin name from namespace
        val result = settings.findPluginConfigByName("MyPlugin")
        assertNotNull(result)
        assertEquals("\\Vendor\\MyPlugin", (result as CakeThreeOrLaterPluginConfig).namespace)
    }

    fun `test findPluginConfigByName backwards compat with simple namespace`() {
        val settings = Settings.getInstance(project)
        settings.state.pluginConfigs = listOf(
            CakeThreeOrLaterPluginConfig(namespace = "Blog", pluginPath = "plugins/Blog")
        )

        val result = settings.findPluginConfigByName("Blog")
        assertNotNull(result)
        assertEquals("Blog", (result as CakeThreeOrLaterPluginConfig).namespace)
        assertEquals("plugins/Blog", result.pluginPath)
    }

    fun `test findPluginConfigByName returns null when no match`() {
        val settings = Settings.getInstance(project)
        settings.state.pluginConfigs = listOf(
            CakeThreeOrLaterPluginConfig(pluginName = "MyPlugin", pluginPath = "plugins/MyPlugin")
        )

        val result = settings.findPluginConfigByName("NonExistent")
        assertNull(result)
    }

    fun `test findPluginConfigByName pluginName takes precedence over namespace derivation`() {
        val settings = Settings.getInstance(project)
        settings.state.pluginConfigs = listOf(
            CakeThreeOrLaterPluginConfig(pluginName = "DebugKit", namespace = "\\CakePHP\\DebugKit", pluginPath = "vendor/cakephp/debug_kit")
        )

        // Should find by explicit pluginName
        val result = settings.findPluginConfigByName("DebugKit")
        assertNotNull(result)
        assertEquals("DebugKit", result!!.pluginName)

        // Should NOT find by namespace-derived name since pluginName is set
        val resultByNamespace = settings.findPluginConfigByName("CakePHP\\DebugKit")
        assertNull(resultByNamespace)
    }

    // ========== CakePHP major version ==========

    fun `test major version comes from composer json when detected`() {
        primeDetector()
        writeProjectFile("composer.json", composerJson(require = "\"cakephp/cakephp\": \"^4.3\""))
        assertEquals(4, detected().cakeThreeOrLaterMajorVersion)
        assertEquals(4, Settings.getInstance(project).cakeMajorVersion)
    }

    fun `test major version is the configured one when composer json gives none`() {
        primeDetector()
        val settings = Settings.getInstance(project)
        assertNull(detected().cakeThreeOrLaterMajorVersion)
        assertEquals(5, settings.cakeMajorVersion)
        settings.loadState(settings.state.copy(cakeMajorVersion = 3))
        assertEquals(3, settings.cakeMajorVersion)
    }

    fun `test major version is the configured one when auto-detection is off`() {
        primeDetector()
        writeProjectFile("composer.json", composerJson())
        val settings = Settings.getInstance(project)
        settings.loadState(settings.state.copy(autoDetect = false, cakeThreeOrLaterForceEnabled = true, cakeMajorVersion = 4))
        assertEquals(4, settings.cakeMajorVersion)
    }

    fun `test major version from a range is the highest it allows`() {
        primeDetector()
        for ((constraint, expected) in listOf(
            ">=4.0 <6.0" to 5,
            ">=3.0 <4.0" to 3,
            ">=4.0 <5.0" to 4,
            ">=4.0 <4.1" to 4,
            ">=4.0 <=4.5" to 4,
            ">=3.5,<4" to 3,
            "3.0 - 4.0" to 4,
            "<5.0" to 4,
            "<=4.5" to 4,
            "<4" to 3,
            ">4.5 <6" to 5,
            "^4.5 || ^5.0" to 5,
            "~3.10 || >=4.0 <6.0" to 5,
        )) {
            writeProjectFile("composer.json", composerJson(require = "\"cakephp/cakephp\": \"$constraint\""))
            assertEquals(constraint, expected, detected().cakeThreeOrLaterMajorVersion)
        }
    }

    fun `test major version with no upper bound is the configured one`() {
        primeDetector()
        for (constraint in listOf(">=4.0", "^4.5 || >=5.0", "dev-master", "*")) {
            writeProjectFile("composer.json", composerJson(require = "\"cakephp/cakephp\": \"$constraint\""))
            assertNull(constraint, detected().cakeThreeOrLaterMajorVersion)
        }
        assertEquals(5, Settings.getInstance(project).cakeMajorVersion)
    }

    fun `test an upper bound below 3 detects CakePHP 2 and not 3`() {
        primeDetector()
        writeProjectFile("composer.json", composerJson(require = "\"cakephp/cakephp\": \"<3.0\""))
        assertTrue(detected().cakeTwoPresent)
        assertFalse(detected().cakeThreeOrLaterPresent)
    }
}
