package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.pluginPrefixOf
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.vfs.VirtualFile

/**
 * The conventions one CakePHP version uses for view files: which plugin a file belongs to, how
 * view names resolve to plugins, and which classes supply a view's helpers.
 */
sealed class ViewConventions(val id: Char) {

    /**
     * The extension of a view file, without its dot.
     */
    abstract fun templateExtension(settings: Settings): String

    /**
     * How many directories above a templates directory the root of its app or plugin is.
     */
    abstract val templatesDirDepth: Int

    /**
     * The plugin [file] belongs to, or null for a file of the app.
     */
    abstract fun pluginOf(file: VirtualFile, projectDir: VirtualFile?, settings: Settings): String?

    /**
     * The prefix a template key has in the app's override directory for [plugin].
     */
    abstract fun overridePrefix(plugin: String): String

    /**
     * A view name without its plugin prefix, and the plugin the prefix names, if it names a
     * configured plugin. Without a prefix, the name resolves in the plugin of whatever renders
     * the view.
     */
    open fun resolveName(name: String, settings: Settings): Pair<String, String?> {
        val prefix = settings.pluginPrefixOf(name) ?: return name to null
        return prefix.rest to prefix.pluginName
    }

    /**
     * The path from the templates root of the template name [path], which has no plugin prefix, when
     * its leading dot puts it there whatever the template path is, or null when it does not.
     */
    open fun dotRootedPath(path: String): String? = null

    /**
     * The directory elements are in, under the templates directory.
     */
    abstract val elementDirectory: String

    /**
     * The directory layouts are in, under the templates directory, when layouts are tracked.
     */
    open val layoutDirectory: String? = null

    /**
     * Whether [templateKey] is the key of a layout.
     */
    fun isLayoutKey(templateKey: String): Boolean =
        layoutDirectory?.let { templateKey.startsWith("$it/") } ?: false

    /**
     * The directory cell templates are in, under the templates directory, on versions with cells.
     */
    open val cellDirectory: String? = null

    /**
     * Whether [templateKey] is the key of a cell's template.
     */
    fun isCellKey(templateKey: String): Boolean =
        cellDirectory?.let { templateKey.startsWith("$it/") } ?: false

    /**
     * Whether the routing prefix of a request adds template directories of its own.
     */
    open val hasRoutingPrefixDirectories: Boolean = true

    /**
     * Whether a `viewPath` property assigned in a controller sets its template path.
     */
    open val readsViewPathProperty: Boolean = false

    /**
     * Whether a `layout` property on a controller names its layout.
     */
    abstract val readsLayoutProperty: Boolean

    /**
     * The methods that name a layout, on a view and on a view builder.
     */
    abstract val layoutSetters: Set<String>

    /**
     * Whether a layout named from a cell's template wraps the cell's output.
     */
    open val cellTemplatesNameLayouts: Boolean = false

    /**
     * The class every application controller extends, when layouts are tracked.
     */
    open val appControllerClass: String? = null

    /**
     * The framework class every controller extends, when layouts are tracked.
     */
    open val frameworkControllerClass: String? = null

    /**
     * Whether a `$helpers` property on the class rendering a view supplies its helpers.
     */
    abstract val readsHelpersProperty: Boolean

    /**
     * The classes that supply the helpers of every view file, whatever renders it.
     */
    abstract fun viewClassReceivers(settings: Settings): List<String>

    /**
     * The receivers of a view file no controller is found rendering.
     */
    abstract val fallbackReceivers: List<String>

    object CakeTwo : ViewConventions('2') {
        override fun templateExtension(settings: Settings) = settings.cakeTwoTemplateExtension

        override val templatesDirDepth = 1

        override fun pluginOf(file: VirtualFile, projectDir: VirtualFile?, settings: Settings) =
            cakeTwoPluginName(file, projectDir, settings)

        override fun overridePrefix(plugin: String) = "Plugin/$plugin/"

        // The framework drops three characters, taking them to be `../`:
        override fun dotRootedPath(path: String): String? =
            if (path.startsWith('.') && path.contains('/')) path.drop(3) else null

        override val elementDirectory = "Elements"

        override val layoutDirectory = "Layouts"

        override val hasRoutingPrefixDirectories = false

        override val readsViewPathProperty = true

        override val readsLayoutProperty = true

        override val layoutSetters = emptySet<String>()

        override val appControllerClass = "\\AppController"

        override val frameworkControllerClass = "\\Controller"

        override val readsHelpersProperty = true

        // The controller's helpers replace the view's own:
        override fun viewClassReceivers(settings: Settings) = emptyList<String>()

        override val fallbackReceivers = listOf("\\AppController")
    }

    class CakeThreeAndLater private constructor(
        id: Char,
        private val fixedExtension: String?,
        override val templatesDirDepth: Int,
        private val overrideDirectory: String,
        override val elementDirectory: String,
        override val layoutDirectory: String,
        override val cellDirectory: String,
        override val readsLayoutProperty: Boolean,
        override val layoutSetters: Set<String>,
        override val cellTemplatesNameLayouts: Boolean,
        override val readsHelpersProperty: Boolean,
    ) : ViewConventions(id) {
        override fun templateExtension(settings: Settings) = fixedExtension ?: settings.cakeTemplateExtension

        override fun pluginOf(file: VirtualFile, projectDir: VirtualFile?, settings: Settings) =
            cakeThreeAndLaterPluginName(file, projectDir, settings, overrideDirectory)

        override fun overridePrefix(plugin: String) = "$overrideDirectory/$plugin/"

        override val frameworkControllerClass = CONTROLLER_PARENT_CLASS

        override fun viewClassReceivers(settings: Settings) = listOf("${settings.appNamespace}\\View\\AppView")

        override val fallbackReceivers = emptyList<String>()

        internal companion object {
            val three = CakeThreeAndLater(
                '3',
                fixedExtension = null,
                templatesDirDepth = 2,
                overrideDirectory = "Plugin",
                elementDirectory = "Element",
                layoutDirectory = "Layout",
                cellDirectory = "Cell",
                readsLayoutProperty = true,
                layoutSetters = setOf("setLayout", "layout"),
                cellTemplatesNameLayouts = true,
                readsHelpersProperty = true,
            )

            val fourAndLater = CakeThreeAndLater(
                '4',
                fixedExtension = "php",
                templatesDirDepth = 1,
                overrideDirectory = "plugin",
                elementDirectory = "element",
                layoutDirectory = "layout",
                cellDirectory = "cell",
                readsLayoutProperty = false,
                layoutSetters = setOf("setLayout"),
                cellTemplatesNameLayouts = false,
                readsHelpersProperty = false,
            )
        }
    }

    companion object {
        internal val cakeThree get() = CakeThreeAndLater.three
        internal val cakeFourAndLater get() = CakeThreeAndLater.fourAndLater

        fun ofId(id: Char): ViewConventions? = listOf(CakeTwo, cakeThree, cakeFourAndLater).firstOrNull { it.id == id }

        /**
         * The plugin of a controller or cell class file, or null for the app.
         */
        fun pluginOfClassFile(project: Project, settings: Settings, file: VirtualFile): String? =
            ofRenderingFile(project, settings, file).pluginOf(file, project.guessProjectDir(), settings)

        /**
         * The conventions of a file that renders templates: a view file, or a controller or cell class.
         */
        fun ofRenderingFile(project: Project, settings: Settings, file: VirtualFile): ViewConventions =
            templatesDirectoryOfViewFile(project, settings, file)?.conventions
                ?: if (isCakeTwoControllerFile(settings, file)) CakeTwo else cakeFourAndLater

        /**
         * The conventions of a file that refers to views: a view file, or a controller.
         */
        fun ofSourceFile(
            project: Project,
            settings: Settings,
            file: VirtualFile,
            isController: Boolean,
        ): ViewConventions? {
            if (isController) {
                return ofRenderingFile(project, settings, file)
            }
            return templatesDirectoryOfViewFile(project, settings, file)?.conventions
        }

        /**
         * The conventions whose layouts a file that refers to views can name. A file's path does not
         * tell a CakePHP 3 controller from a later one, so such a controller can name the layouts of both.
         */
        fun layoutConventionsOf(
            project: Project,
            settings: Settings,
            file: VirtualFile,
            isController: Boolean,
        ): List<ViewConventions> {
            templatesDirectoryOfViewFile(project, settings, file)?.let { return listOf(it.conventions) }
            return when (ofSourceFile(project, settings, file, isController)) {
                null -> emptyList()
                CakeTwo -> listOf(CakeTwo)
                else -> listOf(cakeThree, cakeFourAndLater)
            }
        }
    }
}
