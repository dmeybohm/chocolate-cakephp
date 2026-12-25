package com.daveme.chocolateCakePHP.cell

import com.daveme.chocolateCakePHP.cake.CellName
import com.daveme.chocolateCakePHP.cake.cellClassFqn
import com.daveme.chocolateCakePHP.cake.parseCellName
import com.daveme.chocolateCakePHP.cake.templateNamesFromExpression
import com.daveme.chocolateCakePHP.cake.viewFileOf
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.view.ViewCallResolution
import com.daveme.chocolateCakePHP.view.callOfThis
import com.daveme.chocolateCakePHP.view.cellCallResolution
import com.daveme.chocolateCakePHP.view.createLocationsOf
import com.daveme.chocolateCakePHP.view.viewFileGutterMarker
import com.daveme.chocolateCakePHP.viewfileindex.ViewFileIndexService
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerInfo
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerProvider
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiElement
import com.intellij.util.ProcessingContext
import com.jetbrains.php.lang.psi.elements.MethodReference

/**
 * Where the templates of a cell name are looked for.
 */
private data class CellResolution(val cellName: CellName, val resolution: ViewCallResolution)

/**
 * Gutter icons in view files for the `cell()` calls, which name a cell and through it the
 * templates it renders.
 */
class CellCallLineMarker : RelatedItemLineMarkerProvider() {

    override fun collectNavigationMarkers(
        element: PsiElement,
        result: MutableCollection<in RelatedItemLineMarkerInfo<*>>
    ) {
        val call = callOfThis(element) ?: return
        if (!CellMethodPattern.accepts(call, ProcessingContext())) {
            return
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
        val cellResolutions = cellResolutions(settings, file, call, names)
        val resolutions = cellResolutions.map { it.resolution }
        val locations = createLocationsOf(resolutions) ?: return
        val files = resolutions.flatMap { it.files(project) }.distinct()
        // Only a name whose action CakePHP reads as parseCellName does can have its action added:
        val actionCellNames = names.filter { namesItsAction(it) }.mapNotNull { parseCellName(it) }.toSet()
        val actionResolutions = cellResolutions.filter { it.cellName in actionCellNames }
        result.add(viewFileGutterMarker(
            element,
            files,
            locations,
            createActions = cellCreateActions(call, actionResolutions.map { it.cellName }.distinct()),
            onViewFileCreated = CreateMissingCellActionHandler(call, cellNamesByCreatePath(actionResolutions)),
        ))
    }

    private fun cellResolutions(
        settings: Settings,
        file: VirtualFile,
        call: MethodReference,
        names: List<String>,
    ): List<CellResolution> {
        val cellDirectory = viewFileOf(settings, file)?.conventions?.cellDirectory ?: return emptyList()
        val templates = CellCallTemplates.of(call)
        return names.mapNotNull { parseCellName(it) }.flatMap { cellName ->
            val actionTemplateKeys = {
                ViewFileIndexService.actionTemplateKeys(
                    settings.project,
                    cellClassFqn(settings, cellName),
                    cellName.actionOrDefault,
                )
            }
            templates.templateKeys(cellDirectory, cellName, settings, actionTemplateKeys)
                .mapNotNull { cellCallResolution(settings, file, cellName, it) }
                .map { CellResolution(cellName, it) }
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
    private fun cellNamesByCreatePath(resolutions: List<CellResolution>): Map<String, CellName> =
        resolutions
            .flatMap { (cellName, resolution) -> resolution.createLocations.map { it.fullPath to cellName } }
            .toMap()
}
