package com.daveme.chocolateCakePHP.view.cell

import com.daveme.chocolateCakePHP.cake.cellActions
import com.daveme.chocolateCakePHP.cake.cellClassFqn
import com.daveme.chocolateCakePHP.cake.parseCellName
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.isInterpolatedString
import com.intellij.codeInsight.completion.CompletionContributor
import com.intellij.codeInsight.completion.CompletionParameters
import com.intellij.codeInsight.completion.CompletionProvider
import com.intellij.codeInsight.completion.CompletionResultSet
import com.intellij.codeInsight.completion.CompletionType
import com.intellij.codeInsight.completion.InsertHandler
import com.intellij.codeInsight.completion.InsertionContext
import com.intellij.codeInsight.lookup.LookupElement
import com.intellij.codeInsight.lookup.LookupElementBuilder
import com.intellij.icons.AllIcons
import com.intellij.openapi.project.DumbService
import com.intellij.patterns.PlatformPatterns.psiElement
import com.intellij.psi.impl.source.tree.LeafPsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.ProcessingContext
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.parser.PhpElementTypes
import com.jetbrains.php.lang.psi.elements.ArrayCreationExpression
import com.jetbrains.php.lang.psi.elements.ArrayHashElement
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.ParameterList
import com.jetbrains.php.lang.psi.elements.PhpPsiElement
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

/**
 * Completes the keys of the data argument of `cell()` with the parameter names of the action
 * it calls.
 */
class CellDataKeyCompletionContributor : CompletionContributor() {

    init {
        val provider = CellDataKeyCompletionProvider()
        val pattern = psiElement(LeafPsiElement::class.java)
            .withParent(StringLiteralExpression::class.java)
        extend(CompletionType.BASIC, pattern, provider)
        extend(CompletionType.SMART, pattern, provider)
    }

    private class CellDataKeyCompletionProvider : CompletionProvider<CompletionParameters>() {

        override fun addCompletions(
            parameters: CompletionParameters,
            context: ProcessingContext,
            resultSet: CompletionResultSet
        ) {
            val literal = parameters.position.parent as? StringLiteralExpression ?: return
            val position = dataKeyPositionOf(literal) ?: return
            val project = literal.project
            if (DumbService.getInstance(project).isDumb) {
                return
            }
            val settings = Settings.getInstance(project)
            if (!settings.cakeThreeOrLaterEnabled || settings.cakeMajorVersion < 5) {
                return
            }

            val cellArgument = position.call.parameterList?.parameters?.getOrNull(0)
                as? StringLiteralExpression ?: return
            if (cellArgument.node.isInterpolatedString()) {
                return
            }
            val cellName = parseCellName(cellArgument.contents) ?: return
            val action = PhpIndex.getInstance(project)
                .getClassesByFQN(cellClassFqn(settings, cellName))
                .flatMap { cellActions(it) }
                .firstOrNull { it.name.equals(cellName.actionOrDefault, ignoreCase = true) }
                ?: return

            val written = PsiTreeUtil.getChildrenOfTypeAsList(position.array, ArrayHashElement::class.java)
                .mapNotNull { (it.key as? StringLiteralExpression)?.takeIf { key -> key != literal }?.contents }
                .toSet()
            for (parameter in action.parameters.drop(position.positionalBefore)) {
                if (parameter.isVariadic || parameter.name in written) {
                    continue
                }
                var element = LookupElementBuilder.create(parameter.name)
                    .withIcon(AllIcons.Nodes.Parameter)
                    .withTypeText(parameter.typeDeclaration?.text)
                if (position.loneValue) {
                    element = element.withInsertHandler(KeyArrowInsertHandler)
                }
                resultSet.addElement(element)
            }
        }
    }

    /**
     * A string literal in the data array of a `cell()` call, where a key can be written.
     */
    private class DataKeyPosition(
        val array: ArrayCreationExpression,
        val call: MethodReference,
        val loneValue: Boolean,
        val positionalBefore: Int,
    )

    private companion object {

        fun dataKeyPositionOf(literal: StringLiteralExpression): DataKeyPosition? {
            val wrapper = literal.parent ?: return null
            val hashElement = wrapper.parent as? ArrayHashElement
            val array: ArrayCreationExpression
            val loneValue: Boolean
            val entry: PhpPsiElement
            when {
                hashElement != null && hashElement.key == literal -> {
                    array = hashElement.parent as? ArrayCreationExpression ?: return null
                    loneValue = false
                    entry = hashElement
                }
                wrapper.node.elementType == PhpElementTypes.ARRAY_VALUE &&
                    wrapper.parent is ArrayCreationExpression -> {
                    array = wrapper.parent as ArrayCreationExpression
                    loneValue = true
                    entry = wrapper as? PhpPsiElement ?: return null
                }
                else -> return null
            }
            val parameterList = array.parent as? ParameterList ?: return null
            if (parameterList.parameters.getOrNull(1) != array) {
                return null
            }
            val call = parameterList.parent as? MethodReference ?: return null
            if (!CellMethodPattern.accepts(call, ProcessingContext())) {
                return null
            }
            val positionalBefore = PsiTreeUtil.getChildrenOfTypeAsList(array, PhpPsiElement::class.java)
                .takeWhile { it != entry }
                .count { it.node.elementType == PhpElementTypes.ARRAY_VALUE }
            return DataKeyPosition(array, call, loneValue, positionalBefore)
        }
    }

    /**
     * Writes ` => ` after a key completed where only the key was written.
     */
    private object KeyArrowInsertHandler : InsertHandler<LookupElement> {

        override fun handleInsert(context: InsertionContext, item: LookupElement) {
            val document = context.document
            val text = document.charsSequence
            val quote = text.getOrNull(context.startOffset - 1)?.takeIf { it == '\'' || it == '"' } ?: '\''
            var offset = context.tailOffset
            if (text.getOrNull(offset) != quote) {
                document.insertString(offset, quote.toString())
            }
            offset++
            document.insertString(offset, " => ")
            context.editor.caretModel.moveToOffset(offset + 4)
        }
    }
}
