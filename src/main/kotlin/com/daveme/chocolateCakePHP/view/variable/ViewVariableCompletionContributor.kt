package com.daveme.chocolateCakePHP.view.variable

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.php.PRIMITIVE_TYPES
import com.daveme.chocolateCakePHP.php.lookupCompleteType
import com.daveme.chocolateCakePHP.view.template.viewFileOf
import com.daveme.chocolateCakePHP.view.variable.index.ViewVariableIndexService
import com.intellij.codeInsight.completion.CompletionContributor
import com.intellij.codeInsight.completion.CompletionParameters
import com.intellij.codeInsight.completion.CompletionProvider
import com.intellij.codeInsight.completion.CompletionResultSet
import com.intellij.codeInsight.completion.CompletionType
import com.intellij.codeInsight.lookup.LookupElementBuilder
import com.intellij.openapi.project.DumbService
import com.intellij.patterns.PlatformPatterns
import com.intellij.util.ProcessingContext
import com.jetbrains.php.PhpIcons
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.ConstantReference
import com.jetbrains.php.lang.psi.elements.Variable

class ViewVariableCompletionContributor : CompletionContributor() {
    init {
        extend(
            CompletionType.BASIC,
            PlatformPatterns.psiElement().withParent(ConstantReference::class.java),
            ViewVariableCompletionProvider()
        )
        extend(
            CompletionType.SMART,
            PlatformPatterns.psiElement().withParent(ConstantReference::class.java),
            ViewVariableCompletionProvider()
        )
        extend(
            CompletionType.BASIC,
            PlatformPatterns.psiElement().withParent(Variable::class.java),
            ViewVariableCompletionProvider()
        )
        extend(
            CompletionType.SMART,
            PlatformPatterns.psiElement().withParent(Variable::class.java),
            ViewVariableCompletionProvider()
        )
    }

    class ViewVariableCompletionProvider : CompletionProvider<CompletionParameters>() {
        override fun addCompletions(
            parameters: CompletionParameters,
            context: ProcessingContext,
            result: CompletionResultSet
        ) {
            val element = parameters.position
            val project = element.project
            if (DumbService.getInstance(project).isDumb) {
                return
            }
            val settings = Settings.getInstance(project)
            if (!settings.enabled) {
                return
            }
            val psiFile = element.containingFile
                ?: return
            val file = psiFile.originalFile.virtualFile
                ?: return
            val viewFile = viewFileOf(project, settings, file)
                ?: return

            val viewVarValues = ViewVariableIndexService.lookupVariablesFromViewPathInSmartReadAction(
                project,
                settings,
                viewFile
            )
            val phpIndex = PhpIndex.getInstance(project)
            viewVarValues.forEach { (viewVarName, viewVarType) ->
                // For primitive types, don't try to look them up - they're not classes
                val isPrimitive = viewVarType.phpType.types.all { type ->
                    PRIMITIVE_TYPES.contains(type.lowercase())
                }

                val phpType = if (isPrimitive) {
                    // Don't look up primitive types - use them as-is
                    viewVarType.phpType
                } else {
                    // Look up class/interface types
                    viewVarType.phpType.lookupCompleteType(
                        project,
                        phpIndex,
                        null
                    ).filterUnknown()
                }

                var completion = LookupElementBuilder.create("${'$'}${viewVarName}")
                    .withIcon(PhpIcons.VARIABLE)
                if (phpType.types.size > 0) {
                    completion = completion.withTypeText(phpType.toString())
                }
                result.addElement(completion)
            }
        }
    }

}
