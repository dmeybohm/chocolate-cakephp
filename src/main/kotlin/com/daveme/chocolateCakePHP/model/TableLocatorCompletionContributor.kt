package com.daveme.chocolateCakePHP.model

import com.daveme.chocolateCakePHP.cake.hasGetTableLocatorMethodCall
import com.daveme.chocolateCakePHP.cake.isAnyCellClass
import com.daveme.chocolateCakePHP.cake.isAnyControllerClass
import com.daveme.chocolateCakePHP.cake.isTableLocatorInterface
import com.daveme.chocolateCakePHP.cake.isTableRegistryClass
import com.daveme.chocolateCakePHP.cake.modelSubclasses
import com.daveme.chocolateCakePHP.cake.tableAliasesFromClassFqn
import com.daveme.chocolateCakePHP.core.CompleteStringParameter
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.lookupCompleteType
import com.intellij.codeInsight.completion.CompletionContributor
import com.intellij.codeInsight.completion.CompletionParameters
import com.intellij.codeInsight.completion.CompletionProvider
import com.intellij.codeInsight.completion.CompletionResultSet
import com.intellij.codeInsight.completion.CompletionType
import com.intellij.codeInsight.lookup.LookupElementBuilder
import com.intellij.openapi.project.DumbService
import com.intellij.patterns.PlatformPatterns.psiElement
import com.intellij.psi.impl.source.tree.LeafPsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.ProcessingContext
import com.jetbrains.php.PhpIcons
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.ParameterList
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression
import com.jetbrains.php.lang.psi.resolve.types.PhpType

/**
 * Completes the table name in `$this->fetchTable('Movies')` and
 * `$this->getTableLocator()->get('Movies')`.
 */
class TableLocatorCompletionContributor : CompletionContributor() {

    init {
        val completionProvider = FetchTableCompletionProvider()

        // When typing $this->fetchTable(' or $this->fetchTable(", with a quote
        val stringLiteralPattern = psiElement(LeafPsiElement::class.java)
            .withParent(
                psiElement(StringLiteralExpression::class.java)
                    .withParent(
                        psiElement(ParameterList::class.java)
                            .withParent(
                                psiElement(MethodReference::class.java)
                                    .with(TableLocatorMethodPattern)
                            )
                    )
            )
        extend(
            CompletionType.BASIC,
            stringLiteralPattern,
            completionProvider,
        )
        extend(
            CompletionType.SMART,
            stringLiteralPattern,
            completionProvider,
        )
    }

    class FetchTableCompletionProvider : CompletionProvider<CompletionParameters>() {
        override fun addCompletions(
            completionParameters: CompletionParameters,
            context: ProcessingContext,
            completionResultSet: CompletionResultSet
        ) {
            val methodReference = PsiTreeUtil.getParentOfType(
                completionParameters.position,
                MethodReference::class.java
            ) ?: return

            if (DumbService.getInstance(methodReference.project).isDumb) {
                return
            }

            val settings =
                Settings.getInstance(methodReference.project)
            if (!settings.cakeThreeOrLaterEnabled) {
                return
            }

            val project = methodReference.project
            val phpIndex = PhpIndex.getInstance(methodReference.project)
            val classType = methodReference.classReference?.type ?: return
            val type = classType.lookupCompleteType(project, phpIndex, null)
            if (!hasRequiredType(type)) {
                return
            }
            val stringLiteral = completionParameters.position.parent as? StringLiteralExpression ?: return
            val resultSet = completionResultSet.withPrefixMatcher(literalPrefix(stringLiteral, completionParameters))
            for (tableClass in phpIndex.modelSubclasses(settings)) {
                for (alias in tableAliasesFromClassFqn(settings, tableClass.fqn)) {
                    resultSet.addElement(
                        LookupElementBuilder.create(alias)
                            .withIcon(PhpIcons.FIELD)
                            .withTypeText(tableClass.fqn.removePrefix("\\"))
                            .withInsertHandler(CompleteStringParameter(advanceBeyondClosingParen = true))
                    )
                }
            }
        }

        // An alias has `.` and `/` separators, so match against all of it
        private fun literalPrefix(stringLiteral: StringLiteralExpression, parameters: CompletionParameters): String {
            val valueRange = stringLiteral.valueRange
            val caretInLiteral = (parameters.offset - stringLiteral.textRange.startOffset)
                .coerceIn(valueRange.startOffset, valueRange.endOffset)
            return stringLiteral.text.substring(valueRange.startOffset, caretInLiteral)
        }

        private fun hasRequiredType(type: PhpType): Boolean =
            type.types.any {
                it.isTableLocatorInterface() ||
                    it.isAnyControllerClass() ||
                    it.isAnyCellClass() ||
                    it.hasGetTableLocatorMethodCall() ||
                    it.isTableRegistryClass()
            }
    }
}
