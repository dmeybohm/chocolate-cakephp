package com.daveme.chocolateCakePHP.test.core

import com.daveme.chocolateCakePHP.index.PhpFilesModificationTracker
import com.daveme.chocolateCakePHP.test.BaseTestCase
import com.intellij.openapi.util.Disposer

class PhpFilesModificationTrackerTest : BaseTestCase() {

    override fun setUp() {
        super.setUp()
        resetSettings { autoDetect = false }
    }

    override fun tearDown() {
        try {
            resetSettings {}
        } finally {
            super.tearDown()
        }
    }

    fun `test a PHP file written while the plugin is disabled is counted`() {
        val tracker = PhpFilesModificationTracker(project)
        Disposer.register(testRootDisposable, tracker)
        val before = tracker.modificationCount

        writeFile("src/Movie.php", "<?php\n")

        assertTrue(tracker.modificationCount > before)
    }
}
