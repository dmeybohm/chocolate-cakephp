package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.CakePhpFilesModificationTracker
import com.daveme.chocolateCakePHP.PhpFilesModificationTracker
import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.controllerPathFromControllerFile
import com.daveme.chocolateCakePHP.cake.viewOwnerPathFromFile
import com.daveme.chocolateCakePHP.isAnyCellClass
import com.daveme.chocolateCakePHP.isAnyControllerClass
import com.daveme.chocolateCakePHP.view.viewfileindex.ViewFileIndexService
import com.daveme.chocolateCakePHP.getAllSubclassesRecursively
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ProjectRootManager
import com.intellij.openapi.util.Key
import com.intellij.psi.util.CachedValue
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.AssignmentExpression
import com.jetbrains.php.lang.psi.elements.FieldReference
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.PhpClass
import java.util.concurrent.ConcurrentHashMap

/**
 * The controllers and cells that render a view file.
 */
object RenderingControllers {

    private const val MAX_INCLUDING_FILES = 200

    private val CACHE_KEY = Key.create<CachedValue<ConcurrentHashMap<ViewFile, List<Renderer>>>>(
        "com.daveme.chocolateCakePHP.view.RenderingControllers"
    )

    /**
     * A controller or cell class that renders a view file, the plugin it is in, or null for the app,
     * and the name of the controller, or null for a cell.
     */
    data class Renderer(val fqn: String, val plugin: String?, val controllerName: String?)

    /**
     * The controllers and cells that render [viewFile], directly or through the files that include it.
     */
    fun of(project: Project, viewFile: ViewFile): List<String> =
        renderers(project, viewFile).map { it.fqn }.distinct()

    /**
     * The controllers and cells that render [viewFile], each with its plugin and name.
     */
    fun renderers(project: Project, viewFile: ViewFile): List<Renderer> {
        val tracker = project.getService(PhpFilesModificationTracker::class.java)
        tracker.ensureArmed()
        val cache = CachedValuesManager.getManager(project).getCachedValue(
            project,
            CACHE_KEY,
            {
                CachedValueProvider.Result.create(
                    ConcurrentHashMap<ViewFile, List<Renderer>>(),
                    tracker,
                    ProjectRootManager.getInstance(project),
                    project.getService(CakePhpFilesModificationTracker::class.java),
                    Settings.getInstance(project).modificationTracker,
                )
            },
            false
        )
        return cache.getOrPut(viewFile) { Search(project).find(viewFile) }
    }

    /**
     * Whether [phpClass] looks up a name relative to its template directory in [directory]: its
     * own template directory is [directory], and nothing in the class overrides its template path.
     */
    fun rendersRelativeNamesIn(project: Project, phpClass: PhpClass, directory: String): Boolean {
        val file = phpClass.containingFile?.virtualFile ?: return false
        val viewPath = viewOwnerPathFromFile(project, Settings.getInstance(project), file)?.viewPath
        return viewPath == directory && !overridesTemplatePath(phpClass)
    }

    private fun overridesTemplatePath(phpClass: PhpClass): Boolean =
        phpClass.findOwnFieldByName("viewPath", false) != null ||
            PsiTreeUtil.findChildrenOfType(phpClass, MethodReference::class.java).any {
                it.name.equals("setTemplatePath", ignoreCase = true) ||
                    (it.name.equals("templatePath", ignoreCase = true) && it.parameters.isNotEmpty())
            } ||
            PsiTreeUtil.findChildrenOfType(phpClass, FieldReference::class.java).any {
                it.name == "viewPath" && (it.parent as? AssignmentExpression)?.variable == it
            }

    private class Search(private val project: Project) {
        private val settings = Settings.getInstance(project)
        private val phpIndex = PhpIndex.getInstance(project)
        private val resolution = ViewFileResolution(project, settings)
        private val relativeOwners = HashMap<Pair<String, String>, Boolean>()

        /**
         * A file the walk has reached, with the files it passed through by unprefixed names, which
         * resolve in the plugin of the rendering controller, and the template directories of the
         * directory-relative names it passed through, which the rendering controller must have.
         */
        private data class Step(val viewFile: ViewFile, val pending: Set<ViewFile>, val directories: Set<String>)

        // An element renders in the including view, so walk back through the files that include it:
        fun find(viewFile: ViewFile): List<Renderer> {
            val controllers = linkedSetOf<Renderer>()
            val start = Step(viewFile, emptySet(), emptySet())
            val visited = mutableSetOf(start)
            val queue = ArrayDeque(listOf(start))
            while (queue.isNotEmpty() && visited.size <= MAX_INCLUDING_FILES) {
                ProgressManager.checkCanceled()
                val (current, pending, directories) = queue.removeFirst()
                // Any controller of the project may render a layout, so whatever a layout includes gets them all:
                if (current.structure.isLayoutKey(current.templateKey)) {
                    for (phpClass in allControllers(current.structure)) {
                        val plugin = pluginOf(current, phpClass)
                        if (pendingResolve(pending, plugin) && rendersRelativeNames(phpClass, directories)) {
                            controllers += rendererOf(phpClass, plugin)
                        }
                    }
                    continue
                }
                for (reference in ViewFileIndexService.referencingElementsInSmartReadAction(project, current.templateKey)) {
                    val element = reference.psiElement ?: continue
                    val phpClass = PsiTreeUtil.getParentOfType(element, PhpClass::class.java, false)
                    if (phpClass != null) {
                        if (reference.isCellRender) {
                            continue
                        }
                        val plugin = pluginOf(current, phpClass)
                        if ((phpClass.fqn.isAnyControllerClass() || phpClass.fqn.isAnyCellClass()) &&
                            resolution.resolvesTo(reference.pluginPrefix ?: plugin, current) &&
                            pendingResolve(pending, plugin) &&
                            rendersRelativeNames(phpClass, directories)
                        ) {
                            controllers += rendererOf(phpClass, plugin)
                        }
                        continue
                    }
                    val includingFile = element.containingFile?.virtualFile ?: continue
                    val including = viewFileOf(project, settings, includingFile) ?: continue
                    val prefix = reference.pluginPrefix
                    if (prefix != null && !resolution.resolvesTo(prefix, current)) {
                        continue
                    }
                    val nextDirectories = relativeRenderDirectory(reference, including, current, settings)
                        ?.let { directories + it } ?: directories
                    // A cell inherits the helpers of the view calling it, but renders in its own
                    // plugin and template directory, and an unprefixed cell() name resolves in the app:
                    val next = when {
                        reference.isCellRender ->
                            if (resolution.resolvesTo(prefix, current) && directories.all { it == current.directory })
                                Step(including, emptySet(), emptySet())
                            else
                                continue
                        prefix == null -> Step(including, pending + current, nextDirectories)
                        else -> Step(including, pending, nextDirectories)
                    }
                    if (visited.add(next)) {
                        queue.add(next)
                    }
                }
            }
            return controllers.toList()
        }

        private fun rendererOf(phpClass: PhpClass, plugin: String?): Renderer =
            Renderer(phpClass.fqn, plugin, phpClass.containingFile?.virtualFile?.let { controllerPathFromControllerFile(it) }?.name)

        private fun pendingResolve(pending: Set<ViewFile>, plugin: String?): Boolean =
            pending.all { resolution.resolvesTo(plugin, it) }

        private fun rendersRelativeNames(phpClass: PhpClass, directories: Set<String>): Boolean =
            directories.all { directory ->
                relativeOwners.getOrPut(phpClass.fqn to directory) { rendersRelativeNamesIn(project, phpClass, directory) }
            }

        private fun pluginOf(viewFile: ViewFile, phpClass: PhpClass): String? =
            phpClass.containingFile?.virtualFile?.let { resolution.pluginOf(viewFile.structure, it) }

        private fun isProjectController(phpClass: PhpClass): Boolean =
            phpClass.containingFile?.virtualFile?.let { resolution.isProjectFile(it) } == true

        private fun allControllers(structure: TemplateDirStructure): List<PhpClass> {
            val framework = structure.frameworkControllerClass?.let { phpIndex.getAllSubclassesRecursively(it) }.orEmpty()
            val app = structure.appControllerClass?.let {
                phpIndex.getClassesByFQN(it) + phpIndex.getAllSubclassesRecursively(it)
            }.orEmpty()
            return (framework + app).filter { isProjectController(it) }.distinctBy { it.fqn }
        }
    }
}
