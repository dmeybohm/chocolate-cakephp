package com.daveme.chocolateCakePHP.viewvariable

import com.daveme.chocolateCakePHP.cake.viewFileOf
import com.daveme.chocolateCakePHP.core.PRIMITIVE_TYPES
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.lookupCompleteType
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

/**
 * Completes the variables a template is given, such as `$movies` for `$this->set('movies', $movies)` in
 * the action that renders it.
 */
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
            val viewFile = viewFileOf(settings, file)
                ?: return

            val viewVarValues = ViewVariableIndexService.lookupVariablesFromViewPathInSmartReadAction(
                settings,
                viewFile
            )
            val phpIndex = PhpIndex.getInstance(project)
            viewVarValues.forEach { (viewVarName, viewVarType) ->
                // Primitive types are not classes, so they are not looked up:
                val isPrimitive = viewVarType.phpType.types.all { type ->
                    PRIMITIVE_TYPES.contains(type.lowercase())
                }

                val phpType = if (isPrimitive) {
                    viewVarType.phpType
                } else {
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
