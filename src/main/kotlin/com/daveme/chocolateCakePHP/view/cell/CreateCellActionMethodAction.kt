package com.daveme.chocolateCakePHP.view.cell

import com.daveme.chocolateCakePHP.cake.CellName
import com.daveme.chocolateCakePHP.core.CakeIcons
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.psi.SmartPointerManager
import com.jetbrains.php.lang.psi.elements.MethodReference

/**
 * Adds the action a `cell()` call names for a cell name to the cell class that lacks it.
 */
class CreateCellActionMethodAction(
    call: MethodReference,
    private val cellName: CellName,
) : AnAction("Create Action '${cellName.actionOrDefault}'...", "Create cell action method", CakeIcons.LOGO_PNG) {

    private val callPointer = SmartPointerManager.createPointer(call)

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        val call = callPointer.element
        e.presentation.isEnabledAndVisible = call != null && MissingCellAction.of(call, cellName)?.canCreate == true
    }

    override fun actionPerformed(e: AnActionEvent) {
        val call = callPointer.element ?: return
        createMissingCellAction(call.project, call, cellName)
    }
}
