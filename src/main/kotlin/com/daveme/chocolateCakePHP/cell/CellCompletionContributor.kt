package com.daveme.chocolateCakePHP.cell

import com.daveme.chocolateCakePHP.cake.cellActions
import com.daveme.chocolateCakePHP.cake.cellClassFqn
import com.daveme.chocolateCakePHP.cake.cellNameFromClassFqn
import com.daveme.chocolateCakePHP.cake.cellSubclasses
import com.daveme.chocolateCakePHP.cake.parseCellName
import com.daveme.chocolateCakePHP.cake.unitNamespaces
import com.daveme.chocolateCakePHP.core.Settings
import com.intellij.codeInsight.completion.CompletionContributor
import com.intellij.codeInsight.completion.CompletionParameters
import com.intellij.codeInsight.completion.CompletionProvider
import com.intellij.codeInsight.completion.CompletionResultSet
import com.intellij.codeInsight.completion.CompletionType
import com.intellij.codeInsight.lookup.LookupElementBuilder
import com.intellij.openapi.project.DumbService
import com.intellij.patterns.PlatformPatterns.psiElement
import com.intellij.psi.impl.source.tree.LeafPsiElement
import com.intellij.util.ProcessingContext
import com.jetbrains.php.PhpIcons
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.ParameterList
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

/**
 * Completes the cell name in `$this->cell('Inventory')`, and the action in `$this->cell('Inventory::recent')`.
 */
class CellCompletionContributor : CompletionContributor() {

    init {
        val completionProvider = CellCompletionProvider()

        val stringLiteralPattern = psiElement(LeafPsiElement::class.java)
            .withParent(
                psiElement(StringLiteralExpression::class.java)
                    .withParent(
                        psiElement(ParameterList::class.java)
                            .withParent(
                                psiElement(MethodReference::class.java)
                                    .with(CellMethodPattern)
                            )
                    )
            )
        extend(CompletionType.BASIC, stringLiteralPattern, completionProvider)
        extend(CompletionType.SMART, stringLiteralPattern, completionProvider)
    }

    class CellCompletionProvider : CompletionProvider<CompletionParameters>() {
        override fun addCompletions(
            completionParameters: CompletionParameters,
            context: ProcessingContext,
            completionResultSet: CompletionResultSet
        ) {
            val stringLiteral = completionParameters.position.parent as? StringLiteralExpression ?: return
            val parameterList = stringLiteral.parent as? ParameterList ?: return
            if (parameterList.parameters.getOrNull(0) != stringLiteral) {
                return
            }
            val project = stringLiteral.project
            if (DumbService.getInstance(project).isDumb) {
                return
            }
            val settings = Settings.getInstance(project)
            if (!settings.cakeThreeOrLaterEnabled) {
                return
            }

            // The cell string has `.`, `/` and `::` separators, so match against all of it
            val valueRange = stringLiteral.valueRange
            val caretInLiteral = (completionParameters.offset - stringLiteral.textRange.startOffset)
                .coerceIn(valueRange.startOffset, valueRange.endOffset)
            val prefix = stringLiteral.text.substring(valueRange.startOffset, caretInLiteral)
            val resultSet = completionResultSet.withPrefixMatcher(prefix)
            val phpIndex = PhpIndex.getInstance(project)

            if (prefix.contains("::")) {
                val pluginAndName = prefix.substringBefore("::")
                val cellName = parseCellName(pluginAndName) ?: return
                phpIndex.getClassesByFQN(cellClassFqn(settings, cellName))
                    .flatMap { cellActions(it) }
                    .distinctBy { it.name.lowercase() }
                    .forEach {
                        resultSet.addElement(actionLookupElement(pluginAndName, it).withPresentableText(it.name))
                    }
                return
            }

            val namespaces = unitNamespaces(settings)
            for (cellClass in phpIndex.cellSubclasses(settings)) {
                for ((plugin, namespace) in namespaces) {
                    val name = cellNameFromClassFqn(namespace, cellClass.fqn) ?: continue
                    val lookupString = if (plugin == null) name else "${plugin}.${name}"
                    for (action in cellActions(cellClass)) {
                        if (action.name.equals("display", ignoreCase = true)) {
                            resultSet.addElement(
                                LookupElementBuilder.create(lookupString)
                                    .withIcon(PhpIcons.CLASS)
                                    .withTypeText(cellClass.fqn.removePrefix("\\"))
                            )
                        } else {
                            resultSet.addElement(actionLookupElement(lookupString, action))
                        }
                    }
                }
            }
        }

        private fun actionLookupElement(pluginAndName: String, method: Method) =
            LookupElementBuilder.create("${pluginAndName}::${method.name}")
                .withIcon(PhpIcons.METHOD)
                .withTypeText(method.containingClass?.name)
    }
}
