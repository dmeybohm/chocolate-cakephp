package com.daveme.chocolateCakePHP.test.core

import com.daveme.chocolateCakePHP.CakeThreePluginConfig
import com.daveme.chocolateCakePHP.INDEXED_STATE_KEY
import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.SettingsState
import com.daveme.chocolateCakePHP.allIndexesRebuildRequester
import com.daveme.chocolateCakePHP.rememberIndexedState
import com.daveme.chocolateCakePHP.ui.DataViewTableModel
import com.daveme.chocolateCakePHP.ui.PluginTableModel
import com.intellij.ide.util.PropertiesComponent
import com.intellij.openapi.options.Configurable
import com.intellij.openapi.project.Project
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import javax.swing.JComboBox
import javax.swing.JTextField

// ConfigForm is package-private, so the forms and their fields are reached by reflection.
class SettingsFormsRebuildTest : BasePlatformTestCase() {

    private var requests = 0
    private lateinit var originalRequester: () -> Unit

    override fun setUp() {
        super.setUp()
        originalRequester = allIndexesRebuildRequester
        allIndexesRebuildRequester = { requests++ }
        loadSettings {
            autoDetect = false
            cake3ForceEnabled = true
            cakeMajorVersion = 5
            pluginConfigs = listOf(CakeThreePluginConfig(namespace = "\\TestPlugin", pluginPath = "plugins/TestPlugin"))
        }
        rememberIndexedState(project)
    }

    override fun tearDown() {
        try {
            allIndexesRebuildRequester = originalRequester
            PropertiesComponent.getInstance(project).unsetValue(INDEXED_STATE_KEY)
            loadSettings {}
        } finally {
            super.tearDown()
        }
    }

    private fun loadSettings(block: SettingsState.() -> Unit) {
        val state = Settings.getDefaults(project).state.copy()
        state.block()
        Settings.getInstance(project).loadState(state)
    }

    private fun form(name: String): Configurable {
        val cls = Class.forName("com.daveme.chocolateCakePHP.$name")
        val ctor = cls.getDeclaredConstructor(Project::class.java).apply { isAccessible = true }
        val form = ctor.newInstance(project) as Configurable
        assertNotNull(form.createComponent())
        return form
    }

    private fun field(form: Configurable, name: String): Any =
        form.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(form)

    private val forms = listOf("ConfigForm", "ui.PluginForm", "ui.DataViewsForm")

    fun `test isModified requests no rebuild`() {
        for (name in forms) {
            val form = form(name)
            assertFalse(form.isModified)
        }
        assertEquals(0, requests)
    }

    fun `test apply with nothing changed requests no rebuild`() {
        for (name in forms) {
            form(name).apply()
        }
        assertEquals(0, requests)
    }

    fun `test loading the state of a copy requests no rebuild`() {
        val copy = Settings.fromSettings(Settings.getInstance(project))
        copy.loadState(copy.state.copy(appNamespace = "\\Other"))
        assertEquals(0, requests)
    }

    fun `test a changed namespace on the config form requests one rebuild`() {
        val form = form("ConfigForm")
        (field(form, "appNamespaceTextField") as JTextField).text = "\\Other"
        form.apply()
        assertEquals(1, requests)
    }

    @Suppress("UNCHECKED_CAST")
    fun `test a changed major version on the config form requests one rebuild`() {
        val form = form("ConfigForm")
        (field(form, "cakeVersionComboBox") as JComboBox<Int>).selectedItem = 4
        form.apply()
        assertEquals(1, requests)
    }

    fun `test a removed plugin on the plugin form requests one rebuild`() {
        val form = form("ui.PluginForm")
        (field(form, "pluginTableModel") as PluginTableModel).removeRow(0)
        form.apply()
        assertEquals(1, requests)
    }

    fun `test a removed data view on the data views form requests one rebuild`() {
        val form = form("ui.DataViewsForm")
        (field(form, "dataViewTableModel") as DataViewTableModel).removeRow(0)
        form.apply()
        assertEquals(1, requests)
    }
}
