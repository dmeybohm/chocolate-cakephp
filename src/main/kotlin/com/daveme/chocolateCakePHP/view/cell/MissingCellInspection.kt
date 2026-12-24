package com.daveme.chocolateCakePHP.view.cell

import com.daveme.chocolateCakePHP.core.Settings
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElementVisitor
import com.jetbrains.php.lang.inspections.PhpInspection
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.visitors.PhpElementVisitor

/**
 * A `cell()` call naming a cell class that does not exist.
 */
class MissingCellInspection : PhpInspection() {

    override fun getShortName(): String = "CakePHPMissingCell"

    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        if (!Settings.getInstance(holder.project).cakeThreeOrLaterEnabled) {
            return PsiElementVisitor.EMPTY_VISITOR
        }
        return object : PhpElementVisitor() {
            override fun visitPhpMethodReference(reference: MethodReference) {
                if (!reference.name.equals("cell", ignoreCase = true)) {
                    return
                }
                val missingCell = MissingCell.of(reference) ?: return
                val literal = reference.parameters.firstOrNull() ?: return
                val message = "Cell class '${missingCell.classFqn.removePrefix("\\")}' not found"
                if (missingCell.canCreate) {
                    holder.registerProblem(literal, message, CreateCellQuickFix(missingCell.label))
                } else {
                    holder.registerProblem(literal, message)
                }
            }
        }
    }
}
