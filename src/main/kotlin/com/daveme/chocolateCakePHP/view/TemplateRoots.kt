package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.cake.TemplatesDir
import com.daveme.chocolateCakePHP.cake.VIEW_CLASS
import com.daveme.chocolateCakePHP.cake.ViewConventions
import com.daveme.chocolateCakePHP.cake.cakeTwoUnits
import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.effectivePluginName
import com.daveme.chocolateCakePHP.core.findPluginConfigByName
import com.daveme.chocolateCakePHP.core.findRelativeFile
import com.daveme.chocolateCakePHP.core.pathRelativeToProjectRoot
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.jetbrains.php.PhpIndex

/**
 * A templates directory, named by the directory it is in and its path under that directory,
 * whether or not it exists yet.
 */
internal data class TemplateRoot(val base: VirtualFile, val subPath: String, val conventions: ViewConventions) {

    fun templatesDir(): TemplatesDir? {
        val directory = if (subPath.isEmpty()) base else findRelativeFile(base, subPath) ?: return null
        return TemplatesDir(directory, conventions)
    }

    fun path(projectDir: VirtualFile): String {
        val basePath = pathRelativeToProjectRoot(projectDir, base)
        return listOf(basePath, subPath).filter { it.isNotEmpty() }.joinToString("/")
    }
}

/**
 * The templates directories of the app, its plugins, its themes and the framework, by the
 * conventions of one CakePHP version.
 */
internal class TemplateRoots(
    private val project: Project,
    private val settings: Settings,
    private val conventions: ViewConventions,
) {
    private val root = settings.rootDirectory

    private fun root(base: VirtualFile?, subPath: String): TemplateRoot? =
        base?.let { TemplateRoot(it, subPath, conventions) }

    val app: List<TemplateRoot> by lazy {
        listOfNotNull(
            when (conventions) {
                ViewConventions.CakeTwo -> root(findRelativeFile(root, settings.cakeTwoAppDirectory), "View")
                ViewConventions.cakeThree -> root(findRelativeFile(root, settings.appDirectory), "Template")
                else -> root(findRelativeFile(root, settings.appDirectory)?.parent, "templates")
            }
        )
    }

    val themes: List<TemplateRoot> by lazy {
        val configured = settings.themeConfigs.mapNotNull { settings.configuredDirectory(it.pluginPath) }
        when (conventions) {
            ViewConventions.CakeTwo -> {
                val themed = app.firstOrNull()?.templatesDir()?.directory?.findChild("Themed")
                    ?.children?.filter { it.isDirectory }.orEmpty()
                (configured + themed).distinct().mapNotNull { root(it, "") }
            }
            ViewConventions.cakeThree -> configured.mapNotNull { root(it, "src/Template") }
            else -> configured.mapNotNull { root(it, "templates") }
        }
    }

    val framework: List<TemplateRoot> by lazy {
        // A CakePHP 2 app can also have the framework beside it, in its own `lib` directory:
        val bundled = if (conventions == ViewConventions.CakeTwo) listOfNotNull(root) else emptyList()
        val frameworkDirs = listOfNotNull(findRelativeFile(root, "vendor/cakephp/cakephp")) + bundled +
            frameworkDirsOfViewClass()
        when (conventions) {
            ViewConventions.CakeTwo -> frameworkDirs.mapNotNull { root(it, "lib/Cake/View") }
            ViewConventions.cakeThree -> frameworkDirs.mapNotNull { root(it, "src/Template") }
            else -> frameworkDirs.mapNotNull { root(it, "templates") }
        }.distinct()
    }

    // The directory the framework's View class is installed in, wherever the vendor directory is:
    private fun frameworkDirsOfViewClass(): List<VirtualFile> {
        val (fqn, pathInFramework) = when (conventions) {
            ViewConventions.CakeTwo -> "\\View" to "lib/Cake/View/View.php"
            else -> VIEW_CLASS to "src/View/View.php"
        }
        return PhpIndex.getInstance(project).getClassesByFQN(fqn).mapNotNull { phpClass ->
            val file = phpClass.containingFile?.virtualFile ?: return@mapNotNull null
            if (!file.path.endsWith("/$pathInFramework")) {
                return@mapNotNull null
            }
            generateSequence(file) { it.parent }.drop(pathInFramework.count { it == '/' } + 1).firstOrNull()
        }
    }

    /**
     * The configured plugins other than [plugins], on the versions where a theme is a plugin.
     */
    fun otherPlugins(plugins: List<String>): List<String> =
        if (conventions == ViewConventions.CakeTwo) {
            emptyList()
        } else {
            settings.pluginConfigs
                .map { it.effectivePluginName() }
                .filter { it.isNotEmpty() && it !in plugins }
                .distinct()
        }

    fun plugin(plugin: String): List<TemplateRoot> {
        val config = settings.findPluginConfigByName(plugin)
        val configured = config?.let { settings.configuredDirectory(it.pluginPath) }
        val directories = listOfNotNull(configured, findRelativeFile(root, "plugins/$plugin"))
        return when (conventions) {
            ViewConventions.CakeTwo -> cakeTwoUnits(settings)
                .filter { it.plugin == plugin }
                .mapNotNull { root(it.directory, "View") }
            ViewConventions.cakeThree -> {
                val srcPath = (config as? CakeThreeAndLaterPluginConfig)?.srcPath ?: "src"
                directories.mapNotNull { root(it, "$srcPath/Template") }
            }
            else -> directories.mapNotNull { root(it, "templates") }
        }.distinct()
    }
}

/**
 * The locations and candidates of one file name, under templates directories.
 */
internal class TemplateRootPaths(private val projectDir: VirtualFile, private val filename: String) {

    fun location(root: TemplateRoot, prefix: String = ""): ViewFileLocation {
        val location = ViewFileLocation(
            label = prefix + filename,
            templatesDirPath = root.path(projectDir),
            prefix = prefix,
            relativePath = filename,
        )
        return location.copy(altLabel = location.fullPath)
    }

    fun candidates(roots: List<TemplateRoot>, prefix: String = ""): List<ViewCandidate> =
        roots.mapNotNull { root -> root.templatesDir()?.let { ViewCandidate(it, location(root, prefix)) } }
}
