package com.daveme.chocolateCakePHP.view.navigation

import com.daveme.chocolateCakePHP.cake.CellName
import com.daveme.chocolateCakePHP.cake.cellClassFqn
import com.daveme.chocolateCakePHP.cake.parseCellName
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.view.cell.CellCallTemplates
import com.daveme.chocolateCakePHP.view.cell.CellMethodPattern
import com.daveme.chocolateCakePHP.view.cell.CreateCellAction
import com.daveme.chocolateCakePHP.view.cell.CreateCellActionMethodAction
import com.daveme.chocolateCakePHP.view.cell.CreateMissingCellActionHandler
import com.daveme.chocolateCakePHP.view.cell.MissingCell
import com.daveme.chocolateCakePHP.view.cell.MissingCellAction
import com.daveme.chocolateCakePHP.view.cell.namesItsAction
import com.daveme.chocolateCakePHP.view.template.ElementMethodPattern
import com.daveme.chocolateCakePHP.view.template.RenderMethodPattern
import com.daveme.chocolateCakePHP.view.template.ViewCallResolution
import com.daveme.chocolateCakePHP.view.template.ViewFileLocations
import com.daveme.chocolateCakePHP.view.template.cellCallResolution
import com.daveme.chocolateCakePHP.view.template.index.ViewFileIndexService
import com.daveme.chocolateCakePHP.view.template.templateNamesFromExpression
import com.daveme.chocolateCakePHP.view.template.viewCallNames
import com.daveme.chocolateCakePHP.view.template.viewFileOf
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerInfo
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerProvider
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiElement
import com.intellij.util.ProcessingContext
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.Variable

/**
 * Gutter icons in view files for the `element()`, `render()` and `cell()` calls that name other
 * view files.
 */
class ViewFileLineMarker : RelatedItemLineMarkerProvider() {

    override fun collectNavigationMarkers(
        element: PsiElement,
        result: MutableCollection<in RelatedItemLineMarkerInfo<*>>
    ) {
        // The marker sits on the `$this` of the call, as the controller markers do:
        if (element.firstChild != null) {
            return
        }
        val variable = element.parent as? Variable ?: return
        if (variable.name != "this") {
            return
        }
        val call = variable.parent as? MethodReference ?: return
        val context = ProcessingContext()
        val method = when {
            ElementMethodPattern.accepts(call, context) -> "element"
            RenderMethodPattern.accepts(call, context) -> "render"
            CellMethodPattern.accepts(call, context) -> "cell"
            else -> return
        }

        val project = element.project
        if (DumbService.getInstance(project).isDumb) {
            return
        }
        val settings = Settings.getInstance(project)
        if (!settings.enabled) {
            return
        }
        val file = element.containingFile?.originalFile?.virtualFile ?: return

        val names = templateNamesFromExpression(call.parameters.firstOrNull())
        val cellResolutions = if (method == "cell")
            cellResolutions(project, settings, file, call, names)
        else
            emptyList()
        val resolutions = if (method == "cell")
            cellResolutions.map { it.second }
        else
            viewCallNames(project, settings, file, method, call).distinctBy { it.literal.name }.map { it.resolution }
        val locations = locationsOf(resolutions) ?: return
        val files = resolutions.flatMap { it.files(project) }.distinct()
        // Only a name whose action CakePHP reads as parseCellName does can have its action added:
        val actionCellNames = names.filter { namesItsAction(it) }.mapNotNull { parseCellName(it) }.toSet()
        val actionResolutions = cellResolutions.filter { it.first in actionCellNames }
        val createActions = if (method == "cell")
            cellCreateActions(call, actionResolutions.map { it.first }.distinct())
        else
            emptyList()
        val onViewFileCreated = if (method == "cell")
            CreateMissingCellActionHandler(call, cellNamesByCreatePath(actionResolutions))
        else
            null
        result.add(viewFileGutterMarker(
            element, files, locations, createActions = createActions, onViewFileCreated = onViewFileCreated,
        ))
    }

    private fun cellResolutions(
        project: Project,
        settings: Settings,
        file: VirtualFile,
        call: MethodReference,
        names: List<String>,
    ): List<Pair<CellName, ViewCallResolution>> {
        val cellDirectory = viewFileOf(project, settings, file)?.conventions?.cellDirectory ?: return emptyList()
        val templates = CellCallTemplates.of(call)
        return names.mapNotNull { parseCellName(it) }.flatMap { cellName ->
            val actionTemplateKeys = {
                ViewFileIndexService.actionTemplateKeys(project, cellClassFqn(settings, cellName), cellName.actionOrDefault)
            }
            templates.templateKeys(cellDirectory, cellName, settings, actionTemplateKeys)
                .mapNotNull { cellCallResolution(project, settings, file, cellName, it) }
                .map { cellName to it }
        }
    }

    // Creating the missing cell, or the missing action of each cell name:
    private fun cellCreateActions(call: MethodReference, cellNames: List<CellName>): List<AnAction> {
        val createCell = if (MissingCell.of(call)?.canCreate == true) listOf(CreateCellAction(call)) else emptyList()
        val createActions = cellNames
            .filter { MissingCellAction.of(call, it)?.canCreate == true }
            .map { CreateCellActionMethodAction(call, it) }
        return createCell + createActions
    }

    // The cell name each create path was resolved for, by the path the create actions offer:
    private fun cellNamesByCreatePath(resolutions: List<Pair<CellName, ViewCallResolution>>): Map<String, CellName> =
        resolutions
            .flatMap { (cellName, resolution) -> resolution.createLocations.map { it.fullPath to cellName } }
            .toMap()

    // Every place each name can be created at, spelled out in full when one name has several:
    private fun locationsOf(resolutions: List<ViewCallResolution>): ViewFileLocations? {
        val paths = resolutions.flatMap { resolution ->
            val paths = resolution.createLocations
            if (paths.size > 1) paths.map { it.copy(label = it.fullPath) } else paths
        }
        if (paths.isEmpty()) {
            return null
        }
        return ViewFileLocations(
            defaults = listOf(paths.first()),
            others = paths.drop(1),
            dataViews = emptyList(),
        )
    }
}
