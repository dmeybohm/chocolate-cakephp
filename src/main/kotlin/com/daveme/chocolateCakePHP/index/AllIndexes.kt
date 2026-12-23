package com.daveme.chocolateCakePHP.index

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.configuredmemberindex.CONFIGURED_MEMBER_INDEX_KEY
import com.daveme.chocolateCakePHP.view.assetusageindex.ASSET_USAGE_INDEX_KEY
import com.daveme.chocolateCakePHP.view.viewfileindex.VIEW_FILE_INDEX_KEY
import com.daveme.chocolateCakePHP.view.viewvariableindex.VIEW_VARIABLE_INDEX_KEY
import com.intellij.ide.util.PropertiesComponent
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity
import com.intellij.util.indexing.FileBasedIndex
import org.jetbrains.annotations.VisibleForTesting

internal const val INDEXED_STATE_KEY = "com.daveme.chocolateCakePHP.indexedState"

// Where earlier versions recorded only whether the plugin was enabled:
internal const val ENABLED_WHEN_INDEXED_KEY = "com.daveme.chocolateCakePHP.enabledWhenIndexed"

/**
 * The way a rebuild of all the plugin's indexes is requested.
 */
@VisibleForTesting
internal var allIndexesRebuildRequester: () -> Unit = {
    val fileBasedIndex = FileBasedIndex.getInstance()
    fileBasedIndex.requestRebuild(VIEW_FILE_INDEX_KEY)
    fileBasedIndex.requestRebuild(VIEW_VARIABLE_INDEX_KEY)
    fileBasedIndex.requestRebuild(CONFIGURED_MEMBER_INDEX_KEY)
    fileBasedIndex.requestRebuild(ASSET_USAGE_INDEX_KEY)
}

/**
 * Requests a rebuild of all the plugin's indexes, which record nothing while it is not enabled.
 */
fun requestAllIndexesRebuild() {
    allIndexesRebuildRequester()
}

/**
 * The settings the indexes are built from, once detection is applied: whether the plugin is
 * enabled, the versions enabled, the major version, the namespace and the app directories.
 */
fun indexedStateOf(settings: Settings): String =
    listOf(
        settings.enabled,
        settings.cakeTwoEnabled,
        settings.cakeThreeOrLaterEnabled,
        settings.cakeMajorVersion,
        settings.appNamespace,
        settings.appDirectory,
        settings.cakeTwoAppDirectory,
    ).joinToString("|")

/**
 * Records the settings of the project as the state its indexes were built in.
 */
fun rememberIndexedState(project: Project) {
    val state = indexedStateOf(Settings.getInstance(project))
    PropertiesComponent.getInstance(project).setValue(INDEXED_STATE_KEY, state)
}

/**
 * Rebuilds all the indexes when the plugin is enabled and the settings they are built from differ
 * from the state last recorded. A project with no state recorded only has it recorded, unless an
 * earlier version recorded the plugin as disabled.
 */
@JvmOverloads
fun rebuildIndexesIfStateChanged(project: Project, rebuild: () -> Unit = ::requestAllIndexesRebuild) {
    if (project.isDisposed) {
        return
    }
    val properties = PropertiesComponent.getInstance(project)
    val recorded = properties.getValue(INDEXED_STATE_KEY)
    val wasEnabled = properties.getValue(ENABLED_WHEN_INDEXED_KEY)
    properties.unsetValue(ENABLED_WHEN_INDEXED_KEY)
    val settings = Settings.getInstance(project)
    val current = indexedStateOf(settings)
    properties.setValue(INDEXED_STATE_KEY, current)
    val changed = if (recorded != null) recorded != current else wasEnabled == false.toString()
    if (changed && settings.enabled) {
        rebuild()
    }
}

/**
 * Runs [rebuildIndexesIfStateChanged] in the background.
 */
fun scheduleRebuildIfStateChanged(project: Project) {
    val application = ApplicationManager.getApplication()
    // A rebuild in the middle of a test reindexes the fixture project under it:
    if (application.isUnitTestMode) {
        return
    }
    application.executeOnPooledThread {
        application.runReadAction(Runnable { rebuildIndexesIfStateChanged(project) })
    }
}

/**
 * Checks on project open whether the settings the indexes are built from changed while the
 * project was closed.
 */
class AllIndexesStartupActivity : ProjectActivity {
    override suspend fun execute(project: Project) {
        scheduleRebuildIfStateChanged(project)
    }
}
