package com.daveme.chocolateCakePHP.test.core

import com.daveme.chocolateCakePHP.ENABLED_WHEN_INDEXED_KEY
import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.SettingsState
import com.daveme.chocolateCakePHP.rebuildIndexesIfNewlyEnabled
import com.daveme.chocolateCakePHP.rememberEnabledWhenIndexed
import com.intellij.ide.util.PropertiesComponent
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class AllIndexesRebuildTest : BasePlatformTestCase() {

    private var rebuilds = 0

    override fun setUp() {
        super.setUp()
        PropertiesComponent.getInstance(project).unsetValue(ENABLED_WHEN_INDEXED_KEY)
        setEnabled(false)
    }

    override fun tearDown() {
        try {
            PropertiesComponent.getInstance(project).unsetValue(ENABLED_WHEN_INDEXED_KEY)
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

    private fun setEnabled(enabled: Boolean) {
        loadSettings {
            autoDetect = false
            cake3ForceEnabled = enabled
        }
    }

    private fun sync() = rebuildIndexesIfNewlyEnabled(project) { rebuilds++ }

    fun `test a project with no recorded state is not rebuilt`() {
        setEnabled(true)
        sync()
        sync()

        assertEquals(0, rebuilds)
    }

    fun `test becoming enabled rebuilds once`() {
        sync()
        setEnabled(true)
        sync()
        sync()

        assertEquals(1, rebuilds)
    }

    fun `test becoming disabled does not rebuild`() {
        setEnabled(true)
        sync()
        setEnabled(false)
        sync()

        assertEquals(0, rebuilds)
    }

    fun `test each time it becomes enabled rebuilds`() {
        sync()
        setEnabled(true)
        sync()
        setEnabled(false)
        sync()
        setEnabled(true)
        sync()

        assertEquals(2, rebuilds)
    }

    fun `test a remembered enabled state is not rebuilt`() {
        sync()
        setEnabled(true)
        rememberEnabledWhenIndexed(project)
        sync()

        assertEquals(0, rebuilds)
    }
}
