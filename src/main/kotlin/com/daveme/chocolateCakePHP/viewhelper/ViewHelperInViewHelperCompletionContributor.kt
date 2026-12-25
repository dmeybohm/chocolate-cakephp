package com.daveme.chocolateCakePHP.viewhelper

import com.daveme.chocolateCakePHP.cake.viewHelperSubclasses
import com.daveme.chocolateCakePHP.configuredmember.ConfiguredMemberService
import com.daveme.chocolateCakePHP.configuredmember.MemberKind
import com.daveme.chocolateCakePHP.configuredmember.completeFromLoadedMembers
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.completeFromClasses
import com.daveme.chocolateCakePHP.core.removeFromEnd
import com.intellij.codeInsight.completion.CompletionContributor
import com.intellij.codeInsight.completion.CompletionParameters
import com.intellij.codeInsight.completion.CompletionProvider
import com.intellij.codeInsight.completion.CompletionResultSet
import com.intellij.codeInsight.completion.CompletionType
import com.intellij.openapi.project.DumbService
import com.intellij.patterns.PlatformPatterns
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.ProcessingContext
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.FieldReference

/**
 * Completes the helpers of another helper, such as `$this->Html` inside a helper class.
 */
class ViewHelperInViewHelperCompletionContributor : CompletionContributor() {

    init {
        extend(
            CompletionType.BASIC,
            PlatformPatterns.psiElement().withParent(FieldReference::class.java),
            ViewHelperCompletionProvider()
        )
        extend(
            CompletionType.SMART,
            PlatformPatterns.psiElement().withParent(FieldReference::class.java),
            ViewHelperCompletionProvider()
        )
    }

    private class ViewHelperCompletionProvider : CompletionProvider<CompletionParameters>() {

        override fun addCompletions(
            completionParameters: CompletionParameters,
            processingContext: ProcessingContext,
            completionResultSet: CompletionResultSet
        ) {
            val psiElement = completionParameters.position
            if (DumbService.getInstance(psiElement.project).isDumb) {
                return
            }
            val settings = Settings.getInstance(psiElement.project)
            if (!settings.enabled) {
                return
            }

            val parent = PsiTreeUtil.getParentOfType(
                completionParameters.position,
                FieldReference::class.java
            ) ?: return
            val classReference = parent.classReference ?: return

            if (!classReference.textMatches("\$this")) {
                return
            }
            if (!classReference.type.types.any { it.contains("Helper") }) {
                return
            }

            val type = classReference.type
            val phpIndex = PhpIndex.getInstance(psiElement.project)
            val viewHelperSubclasses = phpIndex.viewHelperSubclasses(settings)
            val filtered = viewHelperSubclasses.filter { !type.types.contains(it.fqn) }

            val isCurrentFileAViewHelper = filtered.size < viewHelperSubclasses.size
            if (!isCurrentFileAViewHelper) {
                return
            }

            val loaded = ConfiguredMemberService.loadedMembers(
                psiElement.project,
                type.types.filter { it.startsWith("\\") && it.contains("Helper") },
                setOf(MemberKind.HELPER)
            )
            completionResultSet.completeFromLoadedMembers(loaded.members)
            if (MemberKind.HELPER in loaded.initializeKinds) {
                return
            }

            completionResultSet.completeFromClasses(
                filtered.filter { it.name.removeFromEnd("Helper", ignoreCase = true) !in loaded.members },
                "Helper"
            )
        }
    }
}
