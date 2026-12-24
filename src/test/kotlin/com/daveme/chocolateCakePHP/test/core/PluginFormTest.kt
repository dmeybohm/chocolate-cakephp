package com.daveme.chocolateCakePHP.test.core

import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.core.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.SettingsState
import com.daveme.chocolateCakePHP.core.ThemeConfig
import com.daveme.chocolateCakePHP.test.BaseTestCase
import com.daveme.chocolateCakePHP.ui.PluginForm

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

    fun `test the rows keep the order of the settings`() {
        resetSettings {
            blogPlugin()
            pluginConfigs = listOf(
                CakeTwoPluginConfig(pluginName = "Shop", pluginPath = "app/Plugin/Shop"),
                CakeTwoPluginConfig(pluginName = "Blog", pluginPath = "app/Plugin/Blog"),
            )
            themeConfigs = listOf(ThemeConfig("app/View/Themed/Red"), ThemeConfig("app/View/Themed/Blue"))
        }

        val (plugins, themes) = tablesIn(PluginForm(project).createComponent())

        assertEquals(listOf("Shop", "Blog"), plugins.map { it.first() })
        assertEquals(listOf("app/View/Themed/Red", "app/View/Themed/Blue"), themes.map { it.first() })
    }

    fun `test the tables do not sort`() {
        resetSettings { blogPlugin() }

        val models = tableModelsIn(PluginForm(project).createComponent())

        assertEquals(2, models.size)
        models.forEach {
            assertFalse(it.isSortable)
            assertNull(it.defaultSortKey)
        }
    }

    fun `test an edited plugin is saved`() {
        resetSettings { blogPlugin() }
        val form = PluginForm(project)
        form.createComponent()
        val edited = CakeThreeAndLaterPluginConfig(
            pluginName = "News",
            namespace = "\\News",
            pluginPath = "plugins/News",
            assetPath = "public",
            srcPath = "source",
        )

        form.setPluginConfig(edited, 0)
        form.apply()

        assertEquals(listOf(edited), Settings.getInstance(project).pluginConfigs)
    }

    fun `test an edited namespace gains its leading backslash`() {
        resetSettings { blogPlugin() }
        val form = PluginForm(project)
        form.createComponent()
        val edited = CakeThreeAndLaterPluginConfig(
            pluginName = "Blog",
            namespace = "Blog",
            pluginPath = "plugins/Blog",
            assetPath = "webroot",
            srcPath = "src",
        )

        form.setPluginConfig(edited, 0)
        form.apply()

        assertEquals(listOf(edited.copy(namespace = "\\Blog")), Settings.getInstance(project).pluginConfigs)
    }

    fun `test an edited theme is saved`() {
        resetSettings {
            blogPlugin()
            themeConfigs = listOf(ThemeConfig("app/View/Themed/Blue", "webroot"))
        }
        val form = PluginForm(project)
        form.createComponent()
        val edited = ThemeConfig("app/View/Themed/Red", "public")

        form.setThemeConfig(edited, 0)
        form.apply()

        assertEquals(listOf(edited), Settings.getInstance(project).themeConfigs)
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

        tableModelsIn(page).first().removeRow(0)

        assertEquals(1, rebuildRequestsOf { form.apply() })
    }
}
