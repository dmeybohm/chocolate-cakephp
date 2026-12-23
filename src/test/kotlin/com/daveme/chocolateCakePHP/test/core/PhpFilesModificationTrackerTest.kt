package com.daveme.chocolateCakePHP.test.core

import com.daveme.chocolateCakePHP.index.PhpFilesModificationTracker
import com.daveme.chocolateCakePHP.test.BaseTestCase
import com.intellij.openapi.util.Disposer

class PhpFilesModificationTrackerTest : BaseTestCase() {

    // The light tests share a project, whose own tracker an earlier test may have armed:
    private lateinit var tracker: PhpFilesModificationTracker

    override fun setUp() {
        super.setUp()
        resetSettings { autoDetect = false }
        tracker = PhpFilesModificationTracker(project)
        Disposer.register(testRootDisposable, tracker)
    }

    override fun tearDown() {
        try {
            resetSettings {}
        } finally {
            super.tearDown()
        }
    }

    fun `test a tracker is not armed while the plugin is disabled`() {
        tracker.ensureArmed()

        assertFalse(tracker.isArmed)
    }

    fun `test a tracker is armed once the plugin is enabled`() {
        tracker.ensureArmed()
        updateSettings { cakeThreeOrLaterForceEnabled = true }
        tracker.ensureArmed()

        assertTrue(tracker.isArmed)
        val before = tracker.modificationCount
        writeFile("src/Movie.php", "<?php\n")
        assertTrue(tracker.modificationCount > before)
    }

    fun `test an armed tracker stays armed when the plugin is disabled`() {
        updateSettings { cakeThreeOrLaterForceEnabled = true }
        tracker.ensureArmed()
        updateSettings { cakeThreeOrLaterForceEnabled = false }
        tracker.ensureArmed()

        assertTrue(tracker.isArmed)
    }
}
