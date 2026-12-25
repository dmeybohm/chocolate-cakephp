package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.core.Settings
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor
import com.jetbrains.php.lang.inspections.PhpInspection
import com.jetbrains.php.lang.psi.elements.AssignmentExpression
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.visitors.PhpElementVisitor

/**
 * A call naming a view file that does not exist.
 */
class MissingViewFileInspection : PhpInspection() {

    override fun getShortName(): String = "CakePHPMissingViewFile"

    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        if (!Settings.getInstance(holder.project).enabled) {
            return PsiElementVisitor.EMPTY_VISITOR
        }
        return object : PhpElementVisitor() {
            // A literal assigned to a variable can be reached from several calls, naming the
            // same file or different ones:
            private val reported = HashSet<Pair<PsiElement, String>>()

            override fun visitPhpMethodReference(reference: MethodReference) {
                if (reference.name?.lowercase() in METHOD_NAMES) {
                    report(reference)
                }
            }

            override fun visitPhpAssignmentExpression(assignment: AssignmentExpression) {
                report(assignment)
            }

            private fun report(call: PsiElement) {
                for (missing in MissingViewFile.allOf(call).filter { reported.add(it.literal to it.path) }) {
                    val message = "View file '${missing.label}' not found"
                    // Choosing among several places needs a popup, and so an editor:
                    if (missing.createLocations.size == 1 || isOnTheFly) {
                        holder.registerProblem(
                            missing.literal,
                            message,
                            CreateViewFileQuickFix(missing.label, missing.path),
                        )
                    } else {
                        holder.registerProblem(missing.literal, message)
                    }
                }
            }
        }
    }

    private companion object {
        val METHOD_NAMES = ViewCallKind.values().map { it.methodName }.toSet() + "settemplate"
    }
}
