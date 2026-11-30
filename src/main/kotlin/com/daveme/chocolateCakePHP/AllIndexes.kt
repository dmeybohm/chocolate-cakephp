package com.daveme.chocolateCakePHP

import com.daveme.chocolateCakePHP.configuredmemberindex.CONFIGURED_MEMBER_INDEX_KEY
import com.daveme.chocolateCakePHP.view.assetusageindex.ASSET_USAGE_INDEX_KEY
import com.daveme.chocolateCakePHP.view.viewfileindex.VIEW_FILE_INDEX_KEY
import com.daveme.chocolateCakePHP.view.viewvariableindex.VIEW_VARIABLE_INDEX_KEY
import com.intellij.ide.util.PropertiesComponent
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity
import com.intellij.util.indexing.FileBasedIndex

internal const val ENABLED_WHEN_INDEXED_KEY = "com.daveme.chocolateCakePHP.enabledWhenIndexed"

/**
 * Requests a rebuild of all the plugin's indexes, which record nothing while it is not enabled.
 */
fun requestAllIndexesRebuild() {
    val fileBasedIndex = FileBasedIndex.getInstance()
    fileBasedIndex.requestRebuild(VIEW_FILE_INDEX_KEY)
    fileBasedIndex.requestRebuild(VIEW_VARIABLE_INDEX_KEY)
    fileBasedIndex.requestRebuild(CONFIGURED_MEMBER_INDEX_KEY)
    fileBasedIndex.requestRebuild(ASSET_USAGE_INDEX_KEY)
}

/**
 * Records whether the plugin is enabled as the state the project's indexes were built in.
 */
fun rememberEnabledWhenIndexed(project: Project) {
    val enabled = Settings.getInstance(project).enabled
    PropertiesComponent.getInstance(project).setValue(ENABLED_WHEN_INDEXED_KEY, enabled.toString())
}

/**
 * Rebuilds all the indexes when the plugin has become enabled since the state last recorded.
 * A project with no state recorded only has it recorded.
 */
fun rebuildIndexesIfNewlyEnabled(project: Project, rebuild: () -> Unit = ::requestAllIndexesRebuild) {
    if (project.isDisposed) {
        return
    }
    val wasEnabled = PropertiesComponent.getInstance(project).getValue(ENABLED_WHEN_INDEXED_KEY)
    rememberEnabledWhenIndexed(project)
    if (wasEnabled == false.toString() && Settings.getInstance(project).enabled) {
        rebuild()
    }
}

/**
 * Runs [rebuildIndexesIfNewlyEnabled] in the background.
 */
fun scheduleRebuildIfNewlyEnabled(project: Project) {
    val application = ApplicationManager.getApplication()
    // A rebuild in the middle of a test reindexes the fixture project under it:
    if (application.isUnitTestMode) {
        return
    }
    application.executeOnPooledThread {
        ReadAction.run<RuntimeException> { rebuildIndexesIfNewlyEnabled(project) }
    }
}

/**
 * Checks on project open whether the plugin became enabled while the project was closed.
 */
class AllIndexesStartupActivity : ProjectActivity {
    override suspend fun execute(project: Project) {
        scheduleRebuildIfNewlyEnabled(project)
    }
}
