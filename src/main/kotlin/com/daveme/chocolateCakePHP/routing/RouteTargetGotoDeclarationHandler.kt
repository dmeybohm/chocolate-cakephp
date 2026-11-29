package com.daveme.chocolateCakePHP.routing

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.routeScopeOf
import com.daveme.chocolateCakePHP.cake.routeTargetFromString
import com.intellij.codeInsight.navigation.actions.GotoDeclarationHandler
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.DumbService
import com.intellij.psi.PsiElement
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

/**
 * Navigates from the strings of a route target: a `controller` key or name to the controller
 * class, an `action` key to the method, and a `prefix` key to the directory of the prefix's
 * namespace.
 */
class RouteTargetGotoDeclarationHandler : GotoDeclarationHandler {

    override fun getGotoDeclarationTargets(psiElement: PsiElement?, offset: Int, editor: Editor): Array<PsiElement>? {
        if (psiElement == null) {
            return PsiElement.EMPTY_ARRAY
        }
        val project = psiElement.project
        if (DumbService.getInstance(project).isDumb) {
            return PsiElement.EMPTY_ARRAY
        }
        val settings = Settings.getInstance(project)
        val literal = psiElement.context as? StringLiteralExpression ?: return PsiElement.EMPTY_ARRAY
        val rules = routeRulesOf(project, settings, literal.containingFile?.virtualFile) ?: return PsiElement.EMPTY_ARRAY
        val position = routeTargetPositionOf(literal) ?: return PsiElement.EMPTY_ARRAY

        val targets: List<PsiElement> = when (position) {
            is RouteTargetPosition.ArrayKey -> {
                val resolved = rules.resolve(position)
                when (position.key) {
                    "controller" -> resolved.flatMap { rules.controllersOf(it) }
                    "action" -> resolved.flatMap { rules.actionMethodsOf(it) }
                    "prefix" -> resolved.flatMap { rules.prefixDirectoriesOf(it) }
                    else -> emptyList()
                }
            }
            is RouteTargetPosition.StringTarget -> stringTargets(rules, position, literal, offset)
            is RouteTargetPosition.Resources ->
                rules.resolveResources(literal.contents, routeScopeOf(position.call))?.let { rules.controllersOf(it) }.orEmpty()
        }
        return targets.distinct().toTypedArray()
    }

    private fun stringTargets(
        rules: RouteRules,
        position: RouteTargetPosition.StringTarget,
        literal: StringLiteralExpression,
        offset: Int,
    ): List<PsiElement> {
        val contents = literal.contents
        val target = routeTargetFromString(contents) ?: return emptyList()
        val resolved = rules.resolveInScope(target, routeScopeOf(position.call)) ?: return emptyList()
        val separator = contents.indexOf("::")
        val caretInValue = offset - literal.textRange.startOffset - literal.valueRange.startOffset
        return if (separator >= 0 && caretInValue > separator + 1)
            rules.actionMethodsOf(resolved)
        else
            rules.controllersOf(resolved)
    }

    override fun getActionText(dataContext: DataContext): String? = null
}
