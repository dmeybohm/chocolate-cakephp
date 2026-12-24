package com.daveme.chocolateCakePHP.test.core

import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.core.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.core.SettingsState
import com.daveme.chocolateCakePHP.core.ThemeConfig
import com.daveme.chocolateCakePHP.test.BaseTestCase
import com.daveme.chocolateCakePHP.ui.PluginForm
import com.daveme.chocolateCakePHP.ui.PluginTableModel
import javax.swing.JTable

class PluginFormTest : BaseTestCase() {

    private fun SettingsState.blogPlugin() {
        autoDetect = false
        cakeThreeOrLaterForceEnabled = true
        pluginConfigs = listOf(
            CakeThreeAndLaterPluginConfig(
                pluginName = "Blog",
                namespace = "\\Blog",
                pluginPath = "plugins/Blog",
                assetPath = "webroot",
                srcPath = "src",
            ),
        )
    }

    fun `test lists the plugins and then the themes`() {
        resetSettings {
            blogPlugin()
            pluginConfigs += CakeTwoPluginConfig(pluginName = "Shop", pluginPath = "app/Plugin/Shop", assetPath = "webroot")
            themeConfigs = listOf(ThemeConfig("app/View/Themed/Blue", "webroot"))
        }

        val page = PluginForm(project).createComponent()

        assertEquals(
            listOf(
                listOf(
                    listOf("Blog", "\\Blog", "plugins/Blog", "src", "webroot", "3+"),
                    listOf("Shop", "", "app/Plugin/Shop", "", "webroot", "2"),
                ),
                listOf(listOf("app/View/Themed/Blue", "webroot")),
            ),
            tablesIn(page),
        )
    }

    fun `test isModified requests no rebuild`() {
        resetSettings { blogPlugin() }
        val form = PluginForm(project)
        form.createComponent()

        assertEquals(0, rebuildRequestsOf { assertFalse(form.isModified) })
    }

    fun `test apply with nothing changed requests no rebuild`() {
        resetSettings { blogPlugin() }
        val form = PluginForm(project)
        form.createComponent()

        assertEquals(0, rebuildRequestsOf { form.apply() })
    }

    fun `test a removed plugin requests one rebuild`() {
        resetSettings { blogPlugin() }
        val form = PluginForm(project)
        val page = form.createComponent()

        (componentsIn(page, JTable::class.java).first().model as PluginTableModel).removeRow(0)

        assertEquals(1, rebuildRequestsOf { form.apply() })
    }
}
