package com.daveme.chocolateCakePHP.view.cell

import com.daveme.chocolateCakePHP.core.Settings
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElementVisitor
import com.jetbrains.php.lang.inspections.PhpInspection
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.visitors.PhpElementVisitor

/**
 * A `cell()` call naming an action its cell class does not have.
 */
class MissingCellActionInspection : PhpInspection() {

    override fun getShortName(): String = "CakePHPMissingCellAction"

    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        if (!Settings.getInstance(holder.project).cakeThreeOrLaterEnabled) {
            return PsiElementVisitor.EMPTY_VISITOR
        }
        return object : PhpElementVisitor() {
            override fun visitPhpMethodReference(reference: MethodReference) {
                if (!reference.name.equals("cell", ignoreCase = true)) {
                    return
                }
                val missingAction = MissingCellAction.of(reference) ?: return
                val literal = reference.parameters.firstOrNull() ?: return
                val message = "Cell action '${missingAction.label}' not found"
                if (missingAction.canCreate) {
                    holder.registerProblem(literal, message, CreateCellActionQuickFix(missingAction.action))
                } else {
                    holder.registerProblem(literal, message)
                }
            }
        }
    }
}
