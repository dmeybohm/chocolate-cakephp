package com.daveme.chocolateCakePHP.cell

import com.daveme.chocolateCakePHP.cake.ActionOwnerKind
import com.daveme.chocolateCakePHP.cake.CellName
import com.daveme.chocolateCakePHP.cake.TemplatesDir
import com.daveme.chocolateCakePHP.cake.ViewConventions
import com.daveme.chocolateCakePHP.cake.cellClassFqn
import com.daveme.chocolateCakePHP.cake.isActionName
import com.daveme.chocolateCakePHP.cake.parseCellName
import com.daveme.chocolateCakePHP.cake.templatesDirectoryOfViewFile
import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.findPluginConfigByName
import com.daveme.chocolateCakePHP.core.findRelativeFile
import com.daveme.chocolateCakePHP.core.isInterpolatedString
import com.daveme.chocolateCakePHP.core.pathRelativeToProjectRoot
import com.daveme.chocolateCakePHP.view.cellCallResolution
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiElement
import com.intellij.util.ProcessingContext
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.parser.PhpElementTypes
import com.jetbrains.php.lang.psi.elements.ArrayCreationExpression
import com.jetbrains.php.lang.psi.elements.ArrayHashElement
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.PhpPsiElement
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression
import com.jetbrains.php.lang.psi.elements.Variable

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
    val actionParameters: List<String> = emptyList(),
) {
    val action: String get() = cellName.actionOrDefault

    /**
     * The cell as the call names it, without its action, such as `Plugin.Name`.
     */
    val label: String get() = listOfNotNull(cellName.plugin, cellName.name).joinToString(".")

    val className: String get() = classFqn.substringAfterLast('\\')

    /**
     * Whether the class and its action can be written in PHP: each part of the cell name and
     * the action are identifiers, and the action is not one of the framework's cell methods.
     */
    val canCreate: Boolean
        get() = cellName.name.split('/').all { isPhpIdentifier(it) } &&
            isPhpIdentifier(action) &&
            isActionName(action, ActionOwnerKind.Cell)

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
            if (!settings.cakeThreeOrLaterEnabled || !CellMethodPattern.accepts(call, ProcessingContext())) {
                return null
            }
            val literal = call.parameters.firstOrNull() as? StringLiteralExpression ?: return null
            if (literal.node.isInterpolatedString()) {
                return null
            }
            val cellName = parseCellName(literal.contents) ?: return null
            val file = call.containingFile?.originalFile?.virtualFile ?: return null
            val projectDir = project.guessProjectDir() ?: return null
            val templatesDir = cellCallTemplatesDir(project, settings, file) ?: return null
            val cellDirectory = templatesDir.conventions.cellDirectory ?: return null

            val sourcePath = sourcePath(settings, projectDir, cellName) ?: return null
            val classFqn = cellClassFqn(settings, cellName)
            if (PhpIndex.getInstance(project).getClassesByFQN(classFqn).isNotEmpty()) {
                return null
            }
            val classPath = listOf(sourcePath, "View/Cell/${cellName.name}Cell.php")
                .filter { it.isNotEmpty() }
                .joinToString("/")

            val templateKeys = CellCallTemplates.of(call)
                .templateKeys(cellDirectory, cellName, settings) { emptyList() }
            val templates = templateKeys.mapNotNull { key ->
                templateOf(project, settings, projectDir, templatesDir, cellName, key)
            }
            return MissingCell(
                cellName = cellName,
                classFqn = classFqn,
                classPath = classPath,
                templates = templates,
                strictTypes = cellStrictTypes(templatesDir),
                actionParameters = actionParameters(call.parameters.getOrNull(1)),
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
            val config = settings.findPluginConfigByName(plugin) as? CakeThreeAndLaterPluginConfig ?: return null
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
            templatesDir: TemplatesDir,
            cellName: CellName,
            templateKey: String,
        ): MissingCellTemplate? {
            val resolution = cellCallResolution(project, settings, templatesDir.conventions, cellName, templateKey)
                ?: return null
            val existing = resolution.candidates.firstNotNullOfOrNull { it.toVirtualFile() }
            if (existing != null) {
                return MissingCellTemplate(pathRelativeToProjectRoot(projectDir, existing), exists = true)
            }
            val createPath = resolution.createLocations.firstOrNull() ?: return null
            return MissingCellTemplate(createPath.fullPath, exists = false)
        }
    }
}

/**
 * The templates directory a `cell()` call in [file] renders from: the one [file] is in, or the
 * app's for a call outside a view file.
 */
fun cellCallTemplatesDir(project: Project, settings: Settings, file: VirtualFile): TemplatesDir? =
    templatesDirectoryOfViewFile(project, settings, file) ?: appTemplatesDir(settings)

private fun appTemplatesDir(settings: Settings): TemplatesDir? {
    val appDir = findRelativeFile(settings.rootDirectory, settings.appDirectory) ?: return null
    appDir.parent?.findChild("templates")?.takeIf { it.isDirectory }
        ?.let { return TemplatesDir(it, ViewConventions.cakeFourAndLater) }
    appDir.findChild("Template")?.takeIf { it.isDirectory }?.let { return TemplatesDir(it, ViewConventions.cakeThree) }
    return null
}

/**
 * Whether cell code written for a call that renders from [templatesDir] declares strict types
 * and gives its actions a `void` return type.
 */
fun cellStrictTypes(templatesDir: TemplatesDir): Boolean = templatesDir.conventions != ViewConventions.cakeThree

private val phpIdentifier = Regex("[A-Za-z_\\u0080-\\uffff][A-Za-z0-9_\\u0080-\\uffff]*")

fun isPhpIdentifier(name: String): Boolean = phpIdentifier.matches(name)

/**
 * The parameters of a cell action that takes [data], the second argument of `cell()`: one for
 * each value of an array literal, named by its key or its variable, or a variadic `...$args`
 * when the array does not say.
 *
 * Keyed values reach the parameters by name on CakePHP 5 and by position on 3 and 4, so the
 * order of the parameters is the order of the values.
 */
fun actionParameters(data: PsiElement?): List<String> {
    if (data == null) {
        return emptyList()
    }
    val variadic = listOf("...\$args")
    val array = data as? ArrayCreationExpression ?: return variadic
    val names = mutableListOf<String>()
    var keyed = false
    for (entry in array.children) {
        val name = when {
            entry is ArrayHashElement -> {
                keyed = true
                (entry.key as? StringLiteralExpression)
                    ?.takeIf { !it.node.isInterpolatedString() }
                    ?.contents
            }
            entry.node.elementType == PhpElementTypes.ARRAY_VALUE -> {
                // A positional value after a keyed one, or spread, can't be a parameter:
                if (keyed || entry.text.startsWith("...")) {
                    null
                } else {
                    ((entry as? PhpPsiElement)?.firstPsiChild as? Variable)?.name ?: "arg${names.size + 1}"
                }
            }
            else -> continue
        }
        if (name == null || name == "this" || !isPhpIdentifier(name) || name in names) {
            return variadic
        }
        names += name
    }
    return names.map { "\$$it" }
}
