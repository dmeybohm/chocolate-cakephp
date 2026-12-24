package com.daveme.chocolateCakePHP.test.core

import com.daveme.chocolateCakePHP.index.CakePhpFilesModificationTracker
import com.daveme.chocolateCakePHP.test.BaseTestCase
import com.intellij.openapi.util.Disposer

class CakePhpFilesModificationTrackerTest : BaseTestCase() {

    private lateinit var tracker: CakePhpFilesModificationTracker

    override fun setUp() {
        super.setUp()
        resetSettings { composerJsonPath = "app/composer.json" }
        tracker = CakePhpFilesModificationTracker(project)
        Disposer.register(testRootDisposable, tracker)
    }

    override fun tearDown() {
        try {
            resetSettings {}
        } finally {
            super.tearDown()
        }
    }

    fun `test a change to the configured composer json runs a listener`() {
        var runs = 0
        tracker.addListener(testRootDisposable) { runs++ }

        writeFile("app/composer.json", "{}")

        assertTrue(runs > 0)
    }

    fun `test a listener is not run once its parent is disposed`() {
        var runs = 0
        val parent = Disposer.newDisposable(testRootDisposable)
        tracker.addListener(parent) { runs++ }
        Disposer.dispose(parent)

        writeFile("app/composer.json", "{}")

        assertEquals(0, runs)
    }
}
