package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.CakeThreePluginConfig
import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.CakeThreeTemplatesDir
import com.daveme.chocolateCakePHP.cake.CellName
import com.daveme.chocolateCakePHP.cake.cellClassFqn
import com.daveme.chocolateCakePHP.cake.parseCellName
import com.daveme.chocolateCakePHP.cake.templatesDirectoryOfViewFile
import com.daveme.chocolateCakePHP.findPluginConfigByName
import com.daveme.chocolateCakePHP.findRelativeFile
import com.daveme.chocolateCakePHP.pathRelativeToProjectRoot
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.ProcessingContext
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.PhpPsiElement
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

/**
 * A template rendered by the call of a missing cell, at the project-relative path it would be
 * created at, or at the path of the file it already reaches.
 */
data class MissingCellTemplate(val path: String, val exists: Boolean)

/**
 * A `cell()` call whose cell class does not exist, with the project-relative paths of the files
 * that would make it.
 */
data class MissingCell(
    val cellName: CellName,
    val classFqn: String,
    val classPath: String,
    val templates: List<MissingCellTemplate>,
    val strictTypes: Boolean,
) {
    val action: String get() = cellName.actionOrDefault

    val className: String get() = classFqn.substringAfterLast('\\')

    val classNamespace: String get() = classFqn.substringBeforeLast('\\').removePrefix("\\")

    companion object {

        /**
         * The missing cell [call] names, or null when its class exists or the plugin cannot
         * tell where the class would go.
         */
        fun of(call: MethodReference): MissingCell? {
            val project = call.project
            if (DumbService.getInstance(project).isDumb) {
                return null
            }
            val settings = Settings.getInstance(project)
            if (!settings.cake3Enabled || !CellMethodPattern.accepts(call, ProcessingContext())) {
                return null
            }
            val literal = call.parameters.firstOrNull() as? StringLiteralExpression ?: return null
            if (PsiTreeUtil.getChildOfType(literal, PhpPsiElement::class.java) != null) {
                return null
            }
            val cellName = parseCellName(literal.contents) ?: return null
            val file = call.containingFile?.originalFile?.virtualFile ?: return null
            val projectDir = project.guessProjectDir() ?: return null
            val templatesDir = templatesDirectoryOfViewFile(project, settings, file) ?: return null
            val cellDirectory = viewFileOf(project, settings, file)?.structure?.cellDirectory ?: return null

            val sourcePath = sourcePath(settings, projectDir, cellName) ?: return null
            val classFqn = cellClassFqn(settings, cellName)
            if (PhpIndex.getInstance(project).getClassesByFQN(classFqn).isNotEmpty()) {
                return null
            }
            val classPath = listOf(sourcePath, "View/Cell/${cellName.name}Cell.php")
                .filter { it.isNotEmpty() }
                .joinToString("/")

            val templateKeys = CellCallTemplates.of(call).templateKeys(cellDirectory, cellName, settings) { emptyList() }
            val templates = templateKeys.mapNotNull { key ->
                templateOf(project, settings, projectDir, file, cellName, key)
            }
            return MissingCell(
                cellName = cellName,
                classFqn = classFqn,
                classPath = classPath,
                templates = templates,
                strictTypes = templatesDir !is CakeThreeTemplatesDir,
            )
        }

        // The app's source directory, or a plugin's when it is configured with a namespace
        // and its directory exists:
        private fun sourcePath(settings: Settings, projectDir: VirtualFile, cellName: CellName): String? {
            val plugin = cellName.plugin
            if (plugin == null) {
                val appDir = findRelativeFile(settings.rootDirectory, settings.appDirectory) ?: return null
                return pathRelativeToProjectRoot(projectDir, appDir)
            }
            val config = settings.findPluginConfigByName(plugin) as? CakeThreePluginConfig ?: return null
            if (config.namespace.trim('\\').isBlank()) {
                return null
            }
            val pluginDir = settings.configuredDirectory(config.pluginPath) ?: return null
            return listOf(pathRelativeToProjectRoot(projectDir, pluginDir), config.srcPath.trim('/'))
                .filter { it.isNotEmpty() }
                .joinToString("/")
        }

        private fun templateOf(
            project: Project,
            settings: Settings,
            projectDir: VirtualFile,
            file: VirtualFile,
            cellName: CellName,
            templateKey: String,
        ): MissingCellTemplate? {
            val resolution = cellCallResolution(project, settings, file, cellName, templateKey) ?: return null
            val existing = resolution.candidates.firstNotNullOfOrNull { it.toVirtualFile() }
            if (existing != null) {
                return MissingCellTemplate(pathRelativeToProjectRoot(projectDir, existing), exists = true)
            }
            val createPath = resolution.createPaths.firstOrNull() ?: return null
            return MissingCellTemplate(createPath.fullPath, exists = false)
        }
    }
}
