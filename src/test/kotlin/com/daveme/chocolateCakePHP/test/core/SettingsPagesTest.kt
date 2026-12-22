package com.daveme.chocolateCakePHP.test.core

import com.daveme.chocolateCakePHP.CakeThreePluginConfig
import com.daveme.chocolateCakePHP.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.ThemeConfig
import com.daveme.chocolateCakePHP.test.BaseTestCase
import com.daveme.chocolateCakePHP.ui.DataViewsForm
import com.daveme.chocolateCakePHP.ui.PluginForm

class SettingsPagesTest : BaseTestCase() {

    fun `test the data views page lists the extensions`() {
        resetSettings { dataViewExtensions = listOf("json", "csv") }

        val page = DataViewsForm(project).createComponent()

        assertEquals(listOf(listOf(listOf("json"), listOf("csv"))), tablesIn(page))
    }

    fun `test the plugins page lists the plugins and then the themes`() {
        resetSettings {
            pluginConfigs = listOf(
                CakeThreePluginConfig(
                    pluginName = "Blog",
                    namespace = "\\Blog",
                    pluginPath = "plugins/Blog",
                    assetPath = "webroot",
                    srcPath = "src",
                ),
                CakeTwoPluginConfig(pluginName = "Shop", pluginPath = "app/Plugin/Shop", assetPath = "webroot"),
            )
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
}
