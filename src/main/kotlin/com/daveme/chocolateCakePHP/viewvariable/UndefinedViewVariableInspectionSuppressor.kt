package com.daveme.chocolateCakePHP.viewvariable

import com.daveme.chocolateCakePHP.cake.viewFileOf
import com.daveme.chocolateCakePHP.core.Settings
import com.intellij.codeInspection.InspectionSuppressor
import com.intellij.codeInspection.SuppressQuickFix
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.openapi.progress.ProcessCanceledException
import com.intellij.psi.PsiElement
import com.jetbrains.php.lang.psi.elements.Variable

/**
 * Suppresses PhpStorm's undefined variable inspection for the variables a template is given.
 */
class UndefinedViewVariableInspectionSuppressor : InspectionSuppressor {

    override fun isSuppressedFor(element: PsiElement, toolId: String): Boolean {
        if (toolId != "PhpUndefinedVariableInspection") {
            return false
        }
        val variable = element as? Variable ?: return false
        val project = element.project
        val settings = Settings.getInstance(project)
        if (!settings.enabled) return false
        return findVariable(settings, variable)
    }

    private fun findVariable(
        settings: Settings,
        variable: Variable
    ): Boolean {
        val psiFile = variable.containingFile ?: return false
        val viewFile = viewFileOf(settings, psiFile) ?: return false

        try {
            return ViewVariableIndexService.variableExistsInViewPath(settings, viewFile, variable.name)
        } catch (e: ProcessCanceledException) {
            throw e
        } catch (e: Exception) {
            thisLogger().warn(e)
            return false
        }
    }

    override fun getSuppressActions(
        element: PsiElement?,
        toolId: String
    ): Array<SuppressQuickFix> = arrayOf()
}
