package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.*
import com.daveme.chocolateCakePHP.files.configuredDirectory
import com.daveme.chocolateCakePHP.files.findRelativeFile
import com.daveme.chocolateCakePHP.files.pathRelativeToProjectRoot
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiFile

//
// This represents either:
//   - the "app" directory in CakePHP 2
//   - the "src" directory in CakePHP 3+
//
sealed interface TopSourceDirectory {
    val directory: VirtualFile
}
sealed interface AppOrSrcDirectory : TopSourceDirectory
class AppDirectory(override val directory: VirtualFile) : AppOrSrcDirectory
class SrcDirectory(override val directory: VirtualFile) : AppOrSrcDirectory

sealed interface TemplatesDir {
    val directory: VirtualFile
    val elementDirName: String
}

data class PluginAndThemeTemplatePaths(
    val paths: List<TemplatesDirWithPath> = listOf(),
    val rootDirectory: VirtualFile? = null,
)

data class AllTemplatePaths(
    val mainTemplatePaths: List<TemplatesDirWithPath>,
    val pluginAndThemeTemplatePaths: PluginAndThemeTemplatePaths = PluginAndThemeTemplatePaths(),
) {
    init {
        require(mainTemplatePaths.isNotEmpty()) { "At least one main template path is required" }
    }

    val allPaths: Sequence<TemplatesDirWithPath>
        get() = mainTemplatePaths.asSequence() + pluginAndThemeTemplatePaths.paths.asSequence()

    fun pluginTemplatePaths(pluginConfig: PluginConfig): PluginTemplatePaths? {
        val pluginDir = configuredDirectory(pluginAndThemeTemplatePaths.rootDirectory, pluginConfig.pluginPath)
            ?: return null
        val paths = pluginAndThemeTemplatePaths.paths.filter { templateDirWithPath ->
            VfsUtil.isAncestor(pluginDir, templateDirWithPath.templatesDir.directory, false)
        }
        return if (paths.isEmpty()) null else PluginTemplatePaths(paths)
    }
}

/**
 * The template directories of a single plugin, of which there is at least one.
 */
class PluginTemplatePaths internal constructor(
    val paths: List<TemplatesDirWithPath>,
)

data class CakeFourAndLaterTemplatesDir(override val directory: VirtualFile): TemplatesDir
{
    override val elementDirName: String
        get() = "element"
}

data class CakeThreeTemplatesDir(override val directory: VirtualFile): TemplatesDir
{
    override val elementDirName: String
        get() = "Element"
}

data class CakeTwoTemplatesDir(override val directory: VirtualFile): TemplatesDir
{
    override val elementDirName: String
        get() = "Elements"
}

data class PluginRootDirectory(val directory: VirtualFile)
data class AppRootDirectory(val directory: VirtualFile)

fun topSourceDirectoryFromSourceFile(settings: Settings, virtualFile: VirtualFile): TopSourceDirectory? {
    val originalFile = virtualFile.parent
    return appOrSrcDirectoryFromSourceFile(settings, originalFile)
}

fun topSourceDirectoryFromSourceFile(settings: Settings, file: PsiFile): TopSourceDirectory? {
    return topSourceDirectoryFromSourceFile(settings, file.virtualFile ?: return null)
}

fun allTemplatePathsFromTopSourceDirectory(
    project: Project,
    settings: Settings,
    topDir: TopSourceDirectory
): AllTemplatePaths? {
    val mainTemplatePaths : MutableList<TemplatesDirWithPath> = mutableListOf()

    // Note: guessProjectDir() is used only for computing relative path strings for display/identification.
    // Actual directory discovery uses appRootDir (derived from the view file context via topDir).
    // If the IDE project is opened at a subdirectory, these relative paths may appear differently
    // but navigation will still work correctly.
    val projectDir = project.guessProjectDir()
        ?: return null

    val appRootDir = AppRootDirectory(settings.rootDirectory ?: return null)

    if (settings.cakeThreeOrLaterEnabled) {
        val srcDir = topDir.directory
        val cakeFourAndLaterViewDir = findRelativeFile(srcDir.parent, "templates")
        if (cakeFourAndLaterViewDir != null) {
            val cakeFourAndLaterPath = pathRelativeToProjectRoot(projectDir, cakeFourAndLaterViewDir)
            mainTemplatePaths.add(
                TemplatesDirWithPath(
                    templatesDir = CakeFourAndLaterTemplatesDir(cakeFourAndLaterViewDir),
                    templatesPath = cakeFourAndLaterPath
                )
            )
        }
        val cakeThreeViewDir = findRelativeFile(srcDir, "Template")
        if (cakeThreeViewDir != null) {
            val cakeThreePath = pathRelativeToProjectRoot(projectDir, cakeThreeViewDir)
            mainTemplatePaths.add(TemplatesDirWithPath(
                templatesDir = CakeThreeTemplatesDir(cakeThreeViewDir),
                templatesPath = cakeThreePath
            ))
        }
    }

    if (settings.cakeTwoEnabled) {
        val cakeTwoViewDir = findRelativeFile(topDir.directory, "View")
        if (cakeTwoViewDir != null) {
            val cakeTwoPath = pathRelativeToProjectRoot(projectDir, cakeTwoViewDir)
            mainTemplatePaths.add(TemplatesDirWithPath(
                templatesDir = CakeTwoTemplatesDir(cakeTwoViewDir),
                templatesPath = cakeTwoPath
            ))
        }
    }

    // Ensure we always have a least one main template path, to simplify code.
    if (mainTemplatePaths.isEmpty()) {
        return null
    }

    val pluginAndThemePaths = pluginAndThemeTemplatePaths(
        projectDir = projectDir,
        appRootDir = appRootDir,
        settings = settings
    )
    return AllTemplatePaths(
        mainTemplatePaths = mainTemplatePaths,
        pluginAndThemeTemplatePaths = pluginAndThemePaths,
    )
}

fun templatesDirectoryOfViewFile(
    project: Project,
    settings: Settings,
    file: VirtualFile
): TemplatesDir? {
    if (!settings.enabled) {
        return null
    }

    val hasCakeFourOrLater = if (settings.cakeThreeOrLaterEnabled)
        file.name.endsWith("php")
    else
        false

    val hasCakeThree = if (settings.cakeThreeOrLaterEnabled)
        file.name.endsWith(settings.cakeTemplateExtension)
    else
        false

    val hasCakeTwo = if (settings.cakeTwoEnabled)
        file.name.endsWith(settings.cakeTwoTemplateExtension)
    else
        false

    val originalFile = file
    var child: VirtualFile? = originalFile.parent ?: return null
    var parent: VirtualFile? = child?.parent
    val projectDir = project.guessProjectDir() ?: return null
    while (child != null && child != projectDir) {
        if (hasCakeFourOrLater && parent?.name == "templates") {
            return CakeFourAndLaterTemplatesDir(parent)
        }
        else if (hasCakeThree && parent != null && matchesAppDirectory(parent, settings) && child.name == "Template") {
            return CakeThreeTemplatesDir(child)
        }
        else if (hasCakeTwo) {
            if (parent != null && matchesCakeTwoAppDirectory(parent, settings) && child.name == "View") {
                return CakeTwoTemplatesDir(child)
            }
            // plugins:
            if (child.name == "View") {
                val grandparent = parent?.parent
                val greatGrandparent = grandparent?.parent
                if (greatGrandparent != null && matchesCakeTwoAppDirectory(greatGrandparent, settings)) {
                    return CakeTwoTemplatesDir(child)
                }
                if (parent != null && configuredCakeTwoPluginOfDirectory(parent, settings) != null) {
                    return CakeTwoTemplatesDir(child)
                }
            }
            // themes:
            // For themed views like app/View/Themed/MyTheme/Movie/view.ctp,
            // the templates directory should be the theme directory (MyTheme),
            // not the Themed directory itself.
            if (parent?.name == "Themed") {
                val grandparent = parent.parent  // View
                val greatGrandparent = grandparent?.parent  // app
                if (grandparent != null && grandparent.name == "View" &&
                    greatGrandparent != null && matchesCakeTwoAppDirectory(greatGrandparent, settings)) {
                    // child is the theme directory (e.g., "MyTheme")
                    return CakeTwoTemplatesDir(child)
                }
            }
        }
        child = parent
        parent = parent?.parent
    }

    return null
}

fun templatesDirectoryOfViewFile(
    project: Project,
    settings: Settings,
    file: PsiFile
): TemplatesDir? {
    return templatesDirectoryOfViewFile(
        project,
        settings,
        file.originalFile.virtualFile ?: return null
    )
}

private fun pluginAndThemeTemplatePaths(
    projectDir: VirtualFile,
    appRootDir: AppRootDirectory,
    settings: Settings,
): PluginAndThemeTemplatePaths {
    if (!settings.enabled) {
        return PluginAndThemeTemplatePaths()
    }

    val hasCakeTwo = settings.cakeTwoEnabled
    val hasCakeThreeOrLater = settings.cakeThreeOrLaterEnabled

    fun templatesDirWithPath(directory: VirtualFile?, templatesDir: (VirtualFile) -> TemplatesDir) =
        directory?.let {
            TemplatesDirWithPath(
                templatesDir = templatesDir(it),
                templatesPath = pathRelativeToProjectRoot(projectDir, it)
            )
        }

    // todo: optimize the filesystem traversals here, as they are doing extra work
    val resultPaths = settings.pluginAndThemeConfigs.flatMap { pluginOrThemeConfig ->
        val pluginDir = configuredDirectory(appRootDir.directory, pluginOrThemeConfig.pluginPath)
            ?: return@flatMap emptyList()
        val results = mutableListOf<TemplatesDirWithPath?>()
        if (hasCakeThreeOrLater && pluginOrThemeConfig !is CakeTwoPluginConfig) {
            results.add(templatesDirWithPath(findRelativeFile(pluginDir, "templates"), ::CakeFourAndLaterTemplatesDir))
            when (pluginOrThemeConfig) {
                is CakeThreeAndLaterPluginConfig -> results.add(templatesDirWithPath(
                    findRelativeFile(pluginDir, "${pluginOrThemeConfig.srcPath}/Template"),
                    ::CakeThreeTemplatesDir
                ))
                is ThemeConfig -> results.add(templatesDirWithPath(
                    findRelativeFile(pluginDir, "src/Template"),
                    ::CakeThreeTemplatesDir
                ))
            }
        }
        if (hasCakeTwo) {
            when (pluginOrThemeConfig) {
                is ThemeConfig -> results.add(templatesDirWithPath(pluginDir, ::CakeTwoTemplatesDir))
                is CakeTwoPluginConfig -> results.add(templatesDirWithPath(
                    findRelativeFile(pluginDir, "View"),
                    ::CakeTwoTemplatesDir
                ))
            }
        }
        results.filterNotNull()
    }.toList()

    return PluginAndThemeTemplatePaths(
        paths = resultPaths,
        rootDirectory = appRootDir.directory,
    )
}

fun pluginRootDirectoryFromTemplatesDir(templatesDir: TemplatesDir): PluginRootDirectory? {
    val dir = when (templatesDir) {
        is CakeFourAndLaterTemplatesDir -> templatesDir.directory.parent     // templates -> root
        is CakeThreeTemplatesDir -> templatesDir.directory.parent?.parent  // Template -> src -> root
        is CakeTwoTemplatesDir -> templatesDir.directory.parent      // View -> root (app/ or plugin/)
    } ?: return null
    return PluginRootDirectory(dir)
}

/**
 * Gets the contextual root directory from a view file (plugin or app root).
 * For CakePHP 4+, this is the parent of the templates directory.
 * For CakePHP 3, this is the parent of the parent of the Template directory (parent of src).
 * For CakePHP 2, this is the parent of the View directory.
 */
fun pluginRootDirectoryFromViewFile(
    project: Project,
    settings: Settings,
    virtualFile: VirtualFile
): PluginRootDirectory? {
    val templatesDir = templatesDirectoryOfViewFile(project, settings, virtualFile) ?: return null
    return pluginRootDirectoryFromTemplatesDir(templatesDir)
}

/**
 * The application root directory, which configured plugin and theme paths are relative to.
 */
fun appRootDirectoryFromViewFile(
    project: Project,
    settings: Settings,
    virtualFile: VirtualFile
): AppRootDirectory? {
    pluginRootDirectoryFromViewFile(project, settings, virtualFile) ?: return null
    return settings.rootDirectory?.let { AppRootDirectory(it) }
}

/**
 * Check if the directory matches the cakeTwoAppDirectory setting.
 * Handles both simple ("app") and nested ("src/app") paths.
 * For nested paths, verifies the directory hierarchy from bottom to top.
 */
internal fun matchesCakeTwoAppDirectory(directory: VirtualFile, settings: Settings): Boolean {
    return matchesNestedAppDirectory(directory, settings.cakeTwoAppDirectory)
}

/**
 * Check if the directory matches the appDirectory setting (CakePHP 3+).
 * Handles both simple ("src") and nested ("foo/src") paths.
 */
internal fun matchesAppDirectory(directory: VirtualFile, settings: Settings): Boolean {
    return matchesNestedAppDirectory(directory, settings.appDirectory)
}

/**
 * Check if a directory matches a potentially nested path.
 * For "src/app", verifies the directory is "app" and its parent is "src".
 */
private fun matchesNestedAppDirectory(directory: VirtualFile, appDirPath: String): Boolean {
    if (!appDirPath.contains("/")) {
        // Simple case: just compare the directory name
        return directory.name == appDirPath
    }
    // Nested case: verify the path from bottom to top
    val pathParts = appDirPath.split("/").reversed()
    var current: VirtualFile? = directory
    for (part in pathParts) {
        if (current == null || current.name != part) {
            return false
        }
        current = current.parent
    }
    return true
}

/**
 * Find a child directory by path, supporting nested paths like "foo/src".
 * Uses findRelativeFile which already handles path splitting.
 */
private fun findNestedChild(parent: VirtualFile, path: String): VirtualFile? {
    return findRelativeFile(parent, path)
}

private fun appOrSrcDirectoryFromSourceFile(
    settings: Settings,
    dir: VirtualFile?
): AppOrSrcDirectory? {
    var child: VirtualFile? = dir
    while (child != null) {
        if (settings.cakeThreeOrLaterEnabled) {
            val appDirChild = findNestedChild(child, settings.appDirectory)
            if (appDirChild != null) {
                return SrcDirectory(appDirChild)
            }
        }
        if (settings.cakeTwoEnabled) {
            if (matchesCakeTwoAppDirectory(child, settings)) {
                return AppDirectory(child)
            }
        }
        child = child.parent
    }
    return null
}


fun isCakeViewFile(project: Project, settings: Settings, file: PsiFile): Boolean {
    return if (templatesDirectoryOfViewFile(project, settings, file) != null)
        true
    else
        false
}

fun isCakeControllerFile(file: VirtualFile): Boolean {
   return file.nameWithoutExtension.endsWith("Controller")
}

fun isCakeControllerFile(file: PsiFile): Boolean {
    val virtualFile = file.virtualFile ?: return false
    return isCakeControllerFile(virtualFile)
}

data class ViewFilePathInfo(
    val templateDirPath: String, // relative to project root.
    val viewFilename: String,
)

fun viewFilePathInfoFromPath(viewFilePath: String): ViewFilePathInfo? {
    val pathPartsList = viewFilePath.split("/".toRegex())
    if (pathPartsList.size < 2) {
        return null
    }
    val lastElements = pathPartsList.takeLast(1)
    val templateDir = pathPartsList.dropLast(1)
    return ViewFilePathInfo(
        templateDirPath = templateDir.joinToString("/"),
        viewFilename = lastElements.first()
    )
}
