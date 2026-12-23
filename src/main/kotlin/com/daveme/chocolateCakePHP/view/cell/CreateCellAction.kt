package com.daveme.chocolateCakePHP.view.cell

import com.daveme.chocolateCakePHP.cake.CakeIcons
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.psi.SmartPointerManager
import com.jetbrains.php.lang.psi.elements.MethodReference

/**
 * Creates the class of the missing cell a `cell()` call names, and the templates it renders.
 */
class CreateCellAction(call: MethodReference) : AnAction("Create Cell...", "Create cell class", CakeIcons.LOGO_PNG) {

    private val callPointer = SmartPointerManager.createPointer(call)

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        val call = callPointer.element
        e.presentation.isEnabledAndVisible = call != null && MissingCell.of(call)?.canCreate == true
    }

    override fun actionPerformed(e: AnActionEvent) {
        val call = callPointer.element ?: return
        val missingCell = MissingCell.of(call) ?: return
        createMissingCell(call.project, missingCell)
    }
}
