package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.cake.templateArgumentFromLiteral
import com.daveme.chocolateCakePHP.cake.templateNamesOfClickedLiteral
import com.daveme.chocolateCakePHP.cake.viewFileOf
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.pluginPrefixOf
import com.intellij.codeInsight.navigation.actions.GotoDeclarationHandler
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.DumbService
import com.intellij.psi.PsiElement
import com.intellij.util.ProcessingContext
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.ParameterList
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

/**
 * Goes from the name in `$this->element('sidebar')` to the element's template.
 */
class ElementGotoDeclarationHandler : GotoDeclarationHandler {

    override fun getGotoDeclarationTargets(psiElement: PsiElement?, i: Int, editor: Editor): Array<PsiElement>? {
        if (psiElement == null) {
            return PsiElement.EMPTY_ARRAY
        }
        if (DumbService.getInstance(psiElement.project).isDumb) {
            return PsiElement.EMPTY_ARRAY
        }
        val project = psiElement.project
        val settings = Settings.getInstance(project)
        if (!settings.enabled) {
            return PsiElement.EMPTY_ARRAY
        }

        // Pattern: $this->element('name')
        // The literal may sit inside a ternary / match / parentheses in the first parameter.
        val stringLiteral = psiElement.context as? StringLiteralExpression ?: return PsiElement.EMPTY_ARRAY
        val argument = templateArgumentFromLiteral(stringLiteral) ?: return PsiElement.EMPTY_ARRAY
        val parameterList = argument.parent as? ParameterList ?: return PsiElement.EMPTY_ARRAY
        val methodRef = parameterList.parent as? MethodReference ?: return PsiElement.EMPTY_ARRAY
        if (!ElementMethodPattern.accepts(methodRef, ProcessingContext())) {
            return PsiElement.EMPTY_ARRAY
        }
        if (parameterList.parameters.getOrNull(0) != argument) {
            return PsiElement.EMPTY_ARRAY
        }

        // Navigate to the branch that was clicked, not every branch
        val names = templateNamesOfClickedLiteral(stringLiteral, argument)
        val containingFile = psiElement.containingFile

        val virtualFile = containingFile.originalFile.virtualFile
        if (virtualFile != null && viewFileOf(settings, virtualFile) != null) {
            return names.flatMap { name ->
                viewCallResolution(settings, virtualFile, "element", name)?.files(project).orEmpty()
            }.distinct().toTypedArray()
        }

        // Outside a view file, such as in a helper:
        return names.flatMap { name ->
            val prefix = settings.pluginPrefixOf(name)
            val elementName = prefix?.rest ?: name
            outsideViewResolution(settings, containingFile, prefix?.pluginName) {
                "${it.elementDirectory}/$elementName"
            }?.files(project).orEmpty()
        }.distinct().toTypedArray()
    }
}
