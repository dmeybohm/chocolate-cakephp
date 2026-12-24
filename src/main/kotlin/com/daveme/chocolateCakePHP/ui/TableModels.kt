package com.daveme.chocolateCakePHP.ui

import com.daveme.chocolateCakePHP.core.Settings
import com.intellij.util.ui.ColumnInfo
import com.intellij.util.ui.ListTableModel

internal fun pluginTableModel(settings: Settings): ListTableModel<PluginEntry> =
    unsortedTableModel(
        settings.pluginConfigs.map { PluginEntry.fromPluginConfig(it) },
        column("Plugin Name") { it.pluginName },
        column("Plugin Namespace") { it.namespace },
        column("Plugin Path") { it.pluginPath },
        column("Source Path") { it.srcPath },
        column("Assets Path") { it.assetPath },
        column("CakePHP Version") { if (it.cakeTwo) "2" else "3+" },
    )

internal fun themeTableModel(settings: Settings): ListTableModel<ThemeEntry> =
    unsortedTableModel(
        settings.themeConfigs.map { ThemeEntry.fromThemeConfig(it) },
        column("Theme Path") { it.pluginPath },
        column("Assets Path") { it.assetPath },
    )

internal fun dataViewTableModel(settings: Settings): ListTableModel<String> =
    unsortedTableModel(
        settings.dataViewExtensions,
        column("Data View Extension") { it },
    )

// The model adds to the list it is given, so it gets a copy. A sort column of -1 is none:
private fun <T> unsortedTableModel(rows: List<T>, vararg columns: ColumnInfo<T, String>): ListTableModel<T> =
    ListTableModel<T>(columns, rows.toMutableList(), -1).apply { isSortable = false }

private fun <T> column(name: String, textOf: (T) -> String): ColumnInfo<T, String> =
    object : ColumnInfo<T, String>(name) {
        override fun valueOf(item: T): String = textOf(item)
    }
