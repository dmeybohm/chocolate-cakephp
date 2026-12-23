package com.daveme.chocolateCakePHP.index

import com.daveme.chocolateCakePHP.Settings
import com.intellij.openapi.Disposable
import com.intellij.openapi.components.Service
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.SimpleModificationTracker
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.openapi.vfs.newvfs.BulkFileListener
import com.intellij.openapi.vfs.newvfs.events.VFileContentChangeEvent
import com.intellij.openapi.vfs.newvfs.events.VFileCreateEvent
import com.intellij.openapi.vfs.newvfs.events.VFileDeleteEvent
import com.intellij.openapi.vfs.newvfs.events.VFileEvent
import com.intellij.openapi.vfs.newvfs.events.VFileMoveEvent
import com.intellij.openapi.vfs.newvfs.events.VFilePropertyChangeEvent
import com.intellij.openapi.fileTypes.FileTypeRegistry
import com.intellij.openapi.vfs.VirtualFile
import com.jetbrains.php.lang.PhpFileType
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Tracks modifications to PHP files in the project.
 *
 * This is used to invalidate caches that depend on PHP file contents,
 * such as the view variable cache which depends on controller files.
 *
 * The tracker only subscribes to VFS changes when first needed while the plugin is
 * enabled for the project. This ensures zero overhead for non-CakePHP projects.
 */
@Service(Service.Level.PROJECT)
class PhpFilesModificationTracker(
    private val project: Project
) : SimpleModificationTracker(), Disposable {

    private val armed = AtomicBoolean()

    /**
     * Whether the tracker is subscribed to PHP file changes.
     */
    val isArmed: Boolean
        get() = armed.get()

    /**
     * Subscribes to PHP file changes if the plugin is enabled for the project and the tracker
     * is not subscribed yet. Safe to call multiple times.
     */
    fun ensureArmed() {
        if (armed.get() || !Settings.getInstance(project).enabled) {
            return
        }
        if (armed.compareAndSet(false, true)) {
            val connection = project.messageBus.connect(this)
            connection.subscribe(VirtualFileManager.VFS_CHANGES, object : BulkFileListener {
                override fun after(events: List<VFileEvent>) {
                    for (e in events) {
                        if (affectsPhpFile(e)) {
                            incModificationCount()
                            break
                        }
                    }
                }
            })
        }
    }

    private fun isPhp(file: VirtualFile) =
        FileTypeRegistry.getInstance().isFileOfType(file, PhpFileType.INSTANCE)

    private fun affectsPhpFile(e: VFileEvent): Boolean {
        val file = when (e) {
            is VFileContentChangeEvent -> e.file
            is VFilePropertyChangeEvent -> e.file
            is VFileMoveEvent -> e.file
            is VFileDeleteEvent -> e.file
            is VFileCreateEvent -> e.file
            else -> null
        } ?: return false

        if (isPhp(file)) return true

        if (e is VFilePropertyChangeEvent && e.propertyName == VirtualFile.PROP_NAME) {
            // On rename we don’t have new VirtualFile yet; fall back to name
            val newName = e.newValue as? String ?: return false
            return newName.endsWith(".php")
        }
        return false
    }

    override fun dispose() {
        // Connection is automatically disposed via parent disposable
    }
}
