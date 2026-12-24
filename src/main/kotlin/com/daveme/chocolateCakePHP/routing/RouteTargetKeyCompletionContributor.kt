package com.daveme.chocolateCakePHP.routing

import com.daveme.chocolateCakePHP.core.Settings
import com.intellij.codeInsight.AutoPopupController
import com.intellij.codeInsight.completion.CompletionContributor
import com.intellij.codeInsight.completion.CompletionParameters
import com.intellij.codeInsight.completion.CompletionProvider
import com.intellij.codeInsight.completion.CompletionResultSet
import com.intellij.codeInsight.completion.CompletionType
import com.intellij.codeInsight.completion.InsertHandler
import com.intellij.codeInsight.completion.InsertionContext
import com.intellij.codeInsight.completion.PrioritizedLookupElement
import com.intellij.codeInsight.lookup.LookupElement
import com.intellij.codeInsight.lookup.LookupElementBuilder
import com.intellij.icons.AllIcons
import com.intellij.openapi.project.DumbService
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.ProcessingContext
import com.jetbrains.php.lang.psi.elements.ArrayHashElement
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

/**
 * Completes the keys of a route target array.
 */
class RouteTargetKeyCompletionContributor : CompletionContributor() {

    init {
        val provider = RouteTargetKeyCompletionProvider()
        extend(CompletionType.BASIC, RouteTargetPatterns.keyForCompletion, provider)
        extend(CompletionType.SMART, RouteTargetPatterns.keyForCompletion, provider)
    }

    private class RouteTargetKeyCompletionProvider : CompletionProvider<CompletionParameters>() {

        override fun addCompletions(
            parameters: CompletionParameters,
            context: ProcessingContext,
            completionResultSet: CompletionResultSet
        ) {
            val literal = parameters.position.parent as? StringLiteralExpression ?: return
            val project = literal.project
            if (DumbService.getInstance(project).isDumb) {
                return
            }
            val settings = Settings.getInstance(project)
            val rules = routeRulesOf(project, settings, literal.containingFile?.originalFile?.virtualFile) ?: return
            val position = routeTargetKeyPositionOf(literal) ?: return
            val method = position.call.name ?: return

            // Keys such as `?` and `_name` are not identifiers, so match against all of the typed text:
            val valueRange = literal.valueRange
            val caretInLiteral = (parameters.offset - literal.textRange.startOffset)
                .coerceIn(valueRange.startOffset, valueRange.endOffset)
            val typed = literal.text.substring(valueRange.startOffset, caretInLiteral)
            val resultSet = completionResultSet.withPrefixMatcher(typed)

            val written = PsiTreeUtil.getChildrenOfTypeAsList(position.array, ArrayHashElement::class.java)
                .mapNotNull { (it.key as? StringLiteralExpression)?.takeIf { key -> key != literal }?.contents }
                .toSet()
            for (key in rules.targetKeys(position.kind, method)) {
                if (key.name in written) {
                    continue
                }
                var element = LookupElementBuilder.create(key.name)
                    .withIcon(AllIcons.Nodes.Parameter)
                    .withTypeText(key.typeText)
                if (position.loneValue) {
                    element = element.withInsertHandler(KeyValueInsertHandler(key))
                }
                val priority = if (key.name in routeTargetKeys) 1.0 else 0.0
                resultSet.addElement(PrioritizedLookupElement.withPriority(element, priority))
            }
        }
    }

    /**
     * Writes `=>` and a value after a key completed where only the key was written.
     */
    private class KeyValueInsertHandler(private val key: RouteTargetKey) : InsertHandler<LookupElement> {

        override fun handleInsert(context: InsertionContext, item: LookupElement) {
            val document = context.document
            val text = document.charsSequence
            val quote = text.getOrNull(context.startOffset - 1)?.takeIf { it == '\'' || it == '"' } ?: '\''
            var offset = context.tailOffset
            if (text.getOrNull(offset) == quote) {
                offset++
            } else {
                document.insertString(offset, quote.toString())
                offset++
            }
            val (value, caretInValue) = when (key.value) {
                RouteTargetKeyValue.STRING -> "$quote$quote" to 1
                RouteTargetKeyValue.ARRAY -> "[]" to 1
                RouteTargetKeyValue.TRUE -> "true" to 4
                RouteTargetKeyValue.FALSE -> "false" to 5
            }
            val inserted = " => $value"
            document.insertString(offset, inserted)
            context.editor.caretModel.moveToOffset(offset + inserted.length - value.length + caretInValue)
            if (key.name in routeTargetKeys && key.value == RouteTargetKeyValue.STRING) {
                context.commitDocument()
                AutoPopupController.getInstance(context.project).scheduleAutoPopup(context.editor)
            }
        }
    }
}
