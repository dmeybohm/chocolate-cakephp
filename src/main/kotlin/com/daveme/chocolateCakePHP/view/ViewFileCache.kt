package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.cake.ViewFile
import com.daveme.chocolateCakePHP.core.CakePhpFilesModificationTracker
import com.daveme.chocolateCakePHP.core.PhpFilesModificationTracker
import com.daveme.chocolateCakePHP.core.Settings
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ProjectRootManager
import com.intellij.openapi.util.Key
import com.intellij.openapi.util.ModificationTracker
import com.intellij.psi.util.CachedValue
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import java.util.concurrent.ConcurrentHashMap

/**
 * What is known of each view file of a project, until a PHP file is saved, the roots or the settings
 * change, or one of the other trackers of the cache does.
 */
class ViewFileCache<T : Any>(
    name: String,
    private val otherTrackers: (Project) -> List<ModificationTracker> = { emptyList() },
) {

    private val key = Key.create<CachedValue<ConcurrentHashMap<ViewFile, T>>>(name)

    /**
     * The value kept for [viewFile], from [compute] when there is none.
     */
    fun get(project: Project, viewFile: ViewFile, compute: () -> T): T {
        val tracker = project.getService(PhpFilesModificationTracker::class.java)
        val values = CachedValuesManager.getManager(project).getCachedValue(
            project,
            key,
            {
                CachedValueProvider.Result.create(
                    ConcurrentHashMap<ViewFile, T>(),
                    listOf(
                        tracker,
                        ProjectRootManager.getInstance(project),
                        project.getService(CakePhpFilesModificationTracker::class.java),
                        Settings.getInstance(project).modificationTracker,
                    ) + otherTrackers(project),
                )
            },
            false,
        )
        return values.getOrPut(viewFile, compute)
    }
}
