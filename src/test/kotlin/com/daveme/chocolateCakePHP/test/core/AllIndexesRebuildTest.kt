package com.daveme.chocolateCakePHP.test.core

import com.daveme.chocolateCakePHP.AllIndexesStartupActivity
import com.daveme.chocolateCakePHP.ENABLED_WHEN_INDEXED_KEY
import com.daveme.chocolateCakePHP.INDEXED_STATE_KEY
import com.daveme.chocolateCakePHP.allIndexesRebuildRequester
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.SettingsState
import com.daveme.chocolateCakePHP.indexedStateCheckScheduler
import com.daveme.chocolateCakePHP.rebuildIndexesIfStateChanged
import com.daveme.chocolateCakePHP.rememberIndexedState
import com.intellij.ide.util.PropertiesComponent
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import kotlinx.coroutines.runBlocking

class AllIndexesRebuildTest : BasePlatformTestCase() {

    private var rebuilds = 0

    override fun setUp() {
        super.setUp()
        PropertiesComponent.getInstance(project).unsetValue(INDEXED_STATE_KEY)
        PropertiesComponent.getInstance(project).unsetValue(ENABLED_WHEN_INDEXED_KEY)
        setEnabled(false)
    }

    override fun tearDown() {
        try {
            PropertiesComponent.getInstance(project).unsetValue(INDEXED_STATE_KEY)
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

    private fun setEnabled(enabled: Boolean, block: SettingsState.() -> Unit = {}) {
        loadSettings {
            autoDetect = false
            cakeThreeOrLaterForceEnabled = enabled
            block()
        }
    }

    private fun sync() = rebuildIndexesIfStateChanged(project) { rebuilds++ }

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
        rememberIndexedState(project)
        sync()

        assertEquals(0, rebuilds)
    }

    fun `test a changed namespace rebuilds once while enabled`() {
        setEnabled(true)
        sync()
        setEnabled(true) { appNamespace = "\\Other" }
        sync()
        sync()

        assertEquals(1, rebuilds)
    }

    fun `test a changed app directory rebuilds once while enabled`() {
        setEnabled(true)
        sync()
        setEnabled(true) { appDirectory = "lib" }
        sync()
        sync()

        assertEquals(1, rebuilds)
    }

    fun `test a changed version rebuilds once while enabled`() {
        setEnabled(true) { cakeMajorVersion = 4 }
        sync()
        setEnabled(true) { cakeMajorVersion = 5 }
        sync()
        sync()

        assertEquals(1, rebuilds)
    }

    fun `test a changed namespace does not rebuild while disabled`() {
        sync()
        setEnabled(false) { appNamespace = "\\Other" }
        sync()

        assertEquals(0, rebuilds)
    }

    fun `test a project opened with saved settings that are not the defaults is not rebuilt`() {
        setEnabled(true) { appNamespace = "\\Other"; cakeMajorVersion = 4 }
        rememberIndexedState(project)
        // Opening the project loads its saved settings again:
        setEnabled(true) { appNamespace = "\\Other"; cakeMajorVersion = 4 }
        sync()

        assertEquals(0, rebuilds)
    }

    fun `test a project an earlier version recorded as disabled is rebuilt once when enabled`() {
        PropertiesComponent.getInstance(project).setValue(ENABLED_WHEN_INDEXED_KEY, "false")
        setEnabled(true)
        sync()
        sync()

        assertEquals(1, rebuilds)
    }

    fun `test a project an earlier version recorded as enabled is not rebuilt`() {
        PropertiesComponent.getInstance(project).setValue(ENABLED_WHEN_INDEXED_KEY, "true")
        setEnabled(true)
        sync()

        assertEquals(0, rebuilds)
    }

    fun `test a change to composer json after startup schedules a check`() {
        val scheduler = indexedStateCheckScheduler
        var checks = 0
        indexedStateCheckScheduler = { checks++ }
        try {
            runBlocking { AllIndexesStartupActivity().execute(project) }
            val checksOnStartup = checks
            myFixture.addFileToProject("composer.json", "{}")

            assertEquals(1, checksOnStartup)
            assertTrue(checks > checksOnStartup)
        } finally {
            indexedStateCheckScheduler = scheduler
        }
    }

    fun `test loading the state of a copy requests no rebuild`() {
        setEnabled(true)
        rememberIndexedState(project)
        val requester = allIndexesRebuildRequester
        var requests = 0
        allIndexesRebuildRequester = { requests++ }
        try {
            val copy = Settings.fromSettings(Settings.getInstance(project))
            copy.loadState(copy.state.copy(appNamespace = "\\Other"))
        } finally {
            allIndexesRebuildRequester = requester
        }

        assertEquals(0, requests)
    }
}
