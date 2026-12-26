package com.daveme.chocolateCakePHP.model

import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.virtualFilesToPsiFiles
import com.intellij.codeInsight.navigation.actions.GotoDeclarationHandler
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiElement
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

/**
 * Goes from an association name in a call such as `$query->contain('Articles.Authors')` to its table
 * class.
 */
class ContainGotoDeclarationHandler : GotoDeclarationHandler {
    override fun getGotoDeclarationTargets(
        sourceElement: PsiElement?,
        offset: Int,
        editor: Editor
    ): Array<PsiElement>? {
        if (sourceElement == null) {
            return PsiElement.EMPTY_ARRAY
        }
        val project = sourceElement.project
        Settings.whenIndexed(project)?.takeIf { it.cakeThreeOrLaterEnabled } ?: return PsiElement.EMPTY_ARRAY

        if (!ContainMethodPatterns.stringForGotoDeclaration.accepts(sourceElement.context)) {
            return PsiElement.EMPTY_ARRAY
        }
        val literal = sourceElement.context as? StringLiteralExpression ?: return PsiElement.EMPTY_ARRAY
        val position = associationPathPosition(literal) ?: return PsiElement.EMPTY_ARRAY

        val contentsStart = literal.textRange.startOffset + literal.valueRange.startOffset
        val segments = literal.contents.split('.')
        var segmentEnd = -1
        val caretIndex = segments.indexOfFirst { segment ->
            segmentEnd += segment.length + 1
            offset - contentsStart <= segmentEnd
        }
        val alias = segments.getOrNull(caretIndex) ?: return PsiElement.EMPTY_ARRAY
        if (alias.isEmpty()) {
            return PsiElement.EMPTY_ARRAY
        }

        val tables = associationPathTables(
            project,
            queryReceiverTables(position.method),
            position.enclosingSegments + segments.take(caretIndex),
        )
        val hasHops = position.enclosingSegments.isNotEmpty() || caretIndex > 0
        if (tables.isEmpty() && hasHops) {
            return PsiElement.EMPTY_ARRAY
        }
        val phpIndex = PhpIndex.getInstance(project)
        val tableClasses = associationTargetTables(project, tables, alias)
            .flatMap { phpIndex.getClassesByFQN(it) }
        if (tableClasses.isEmpty()) {
            return PsiElement.EMPTY_ARRAY
        }

        val virtualFiles = tableClasses.mapNotNull { it.containingFile?.virtualFile }.toSet()
        return virtualFilesToPsiFiles(project, virtualFiles).toTypedArray()
    }
}
