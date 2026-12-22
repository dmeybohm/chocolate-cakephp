package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.CakePhpFilesModificationTracker
import com.daveme.chocolateCakePHP.PhpFilesModificationTracker
import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.controllerPathFromControllerFile
import com.daveme.chocolateCakePHP.isAnyCellClass
import com.daveme.chocolateCakePHP.isAnyControllerClass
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
import com.jetbrains.php.lang.psi.elements.PhpClass
import org.jetbrains.annotations.VisibleForTesting
import java.util.concurrent.ConcurrentHashMap

/**
 * The controllers and cells that render a view file.
 */
object RenderingControllers {

    private const val MAX_INCLUDING_FILES = 200

    // Most files that render a common name don't reach the template, so they have a limit of their own:
    private const val MAX_RELATIVE_RENDERS = 2000

    private val CACHE_KEY = Key.create<CachedValue<ConcurrentHashMap<ViewFile, List<Renderer>>>>(
        "com.daveme.chocolateCakePHP.view.RenderingControllers"
    )

    /**
     * A controller or cell class that renders a view file, the plugin it is in, or null for the app,
     * the name of the controller, or null for a cell, and the template path the file renders under.
     */
    data class Renderer(val fqn: String, val plugin: String?, val controllerName: String?, val path: TemplatePath) {
        /**
         * The context of a name in the view file, or null when the template path can't be read.
         */
        fun context(structure: TemplateDirStructure): TemplateContext? =
            (path as? TemplatePath.Known)?.context(structure, plugin, controllerName)
    }

    /**
     * The controllers and cells that render [viewFile], directly or through the files that include it.
     */
    fun of(project: Project, viewFile: ViewFile): List<String> =
        renderers(project, viewFile).map { it.fqn }.distinct()

    /**
     * The controllers and cells that render [viewFile], each with its plugin and name, once for each
     * template path it renders the file under.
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
        return cache.getOrPut(viewFile) { find(project, viewFile) }
    }

    /**
     * The same as [renderers], found anew, following at most [maxRelativeRenders] relative
     * `render()` calls.
     */
    @VisibleForTesting
    fun find(project: Project, viewFile: ViewFile, maxRelativeRenders: Int = MAX_RELATIVE_RENDERS): List<Renderer> =
        Search(project, maxRelativeRenders).find(viewFile)

    private class Search(private val project: Project, private val maxRelativeRenders: Int) {
        private val settings = Settings.getInstance(project)
        private val phpIndex = PhpIndex.getInstance(project)
        private val resolution = ViewFileResolution(project, settings)

        /**
         * A file the walk has reached, with the files it passed through by unprefixed names, which
         * resolve in the plugin of the rendering controller, and the relative `render()` calls it
         * passed through, which must reach their templates from the rendering controller. A file a
         * cell renders is under the cell's path [cellPath], whatever renders the view calling it.
         */
        private data class Step(
            val viewFile: ViewFile,
            val pending: Set<ViewFile>,
            val renders: Set<RelativeRender>,
            val cellPath: TemplatePath? = null,
        )

        // An element renders in the including view, so walk back through the files that include it:
        fun find(viewFile: ViewFile): List<Renderer> {
            val controllers = linkedSetOf<Renderer>()
            val start = Step(viewFile, emptySet(), emptySet())
            val visited = mutableSetOf(start)
            val queue = ArrayDeque(listOf(start))
            var includingFiles = 1
            var relativeRenders = 0
            var filesIncludingCallers = 0
            while (queue.isNotEmpty() && includingFiles <= MAX_INCLUDING_FILES) {
                ProgressManager.checkCanceled()
                val (current, pending, renders, cellPath) = queue.removeFirst()
                // Any controller of the project may render a layout, so whatever a layout includes gets them
                // all, and nothing says which path they render it under:
                if (current.structure.isLayoutKey(current.templateKey)) {
                    for (phpClass in allControllers(current.structure)) {
                        val plugin = pluginOf(current, phpClass)
                        if (pendingResolve(pending, plugin) && renders.isEmpty()) {
                            controllers += rendererOf(phpClass, plugin, cellPath ?: TemplatePath.Unreadable)
                        }
                    }
                    continue
                }
                val references = indexedReferencesTo(project, settings, current) { _, _ -> relativeRenders++ < maxRelativeRenders }
                for (reference in references) {
                    val element = reference.psiElement ?: continue
                    val phpClass = PsiTreeUtil.getParentOfType(element, PhpClass::class.java, false)
                    if (phpClass != null) {
                        if (reference.isCellRender) {
                            continue
                        }
                        val plugin = pluginOf(current, phpClass)
                        if ((phpClass.fqn.isAnyControllerClass() || phpClass.fqn.isAnyCellClass()) &&
                            resolution.resolvesTo(reference.pluginPrefix ?: plugin, current) &&
                            pendingResolve(pending, plugin)
                        ) {
                            templatePathsOf(settings, reference, plugin, current)
                                .map { rendererOf(phpClass, plugin, it) }
                                .filter { reachesByRenders(it, current.structure, renders) }
                                .mapTo(controllers) { if (cellPath != null) it.copy(path = cellPath) else it }
                        }
                        continue
                    }
                    val includingFile = element.containingFile?.virtualFile ?: continue
                    val including = viewFileOf(project, settings, includingFile) ?: continue
                    val prefix = reference.pluginPrefix
                    if (prefix != null && !resolution.resolvesTo(prefix, current)) {
                        continue
                    }
                    val nextRenders = relativeRenderOf(project, settings, includingFile, reference.relativeName, including, current)
                        ?.let { renders + it } ?: renders
                    // A cell inherits the helpers of the view calling it, but renders in its own
                    // plugin and template directory, and an unprefixed cell() name resolves in the app:
                    val next = when {
                        reference.isCellRender ->
                            if (resolution.resolvesTo(prefix, current) && renders.all { it.reachesIn(cellContext(current), settings) })
                                Step(including, emptySet(), emptySet(), cellPath ?: cellPathOf(current))
                            else
                                continue
                        prefix == null -> Step(including, pending + current, nextRenders, cellPath)
                        else -> Step(including, pending, nextRenders, cellPath)
                    }
                    if (!visited.add(next)) {
                        continue
                    }
                    if (next.renders.isEmpty()) {
                        includingFiles += 1
                    } else if (reference.relativeName == null && ++filesIncludingCallers > maxRelativeRenders) {
                        continue
                    }
                    queue.add(next)
                }
            }
            return controllers.toList()
        }

        private fun rendererOf(phpClass: PhpClass, plugin: String?, path: TemplatePath): Renderer =
            Renderer(phpClass.fqn, plugin, phpClass.containingFile?.virtualFile?.let { controllerPathFromControllerFile(it) }?.name, path)

        private fun pendingResolve(pending: Set<ViewFile>, plugin: String?): Boolean =
            pending.all { resolution.resolvesTo(plugin, it) }

        private fun reachesByRenders(renderer: Renderer, structure: TemplateDirStructure, renders: Set<RelativeRender>): Boolean =
            renders.isEmpty() ||
                renderer.context(structure)?.let { context -> renders.all { it.reachesIn(context, settings) } } == true

        private fun cellPathOf(cellTemplate: ViewFile): TemplatePath.Known =
            TemplatePath.Known(cellTemplate.directory.removeSuffix("/"))

        private fun cellContext(cellTemplate: ViewFile): TemplateContext =
            cellPathOf(cellTemplate).context(cellTemplate.structure, cellTemplate.plugin, controllerName = null)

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
