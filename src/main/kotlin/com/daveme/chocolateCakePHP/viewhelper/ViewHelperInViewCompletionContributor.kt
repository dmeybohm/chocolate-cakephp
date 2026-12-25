package com.daveme.chocolateCakePHP.viewhelper

import com.daveme.chocolateCakePHP.cake.isCakeViewFile
import com.daveme.chocolateCakePHP.cake.viewFileOf
import com.daveme.chocolateCakePHP.cake.viewHelperSubclasses
import com.daveme.chocolateCakePHP.cake.viewType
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
 * Completes the helpers of a template, such as `$this->Html`.
 */
class ViewHelperInViewCompletionContributor : CompletionContributor() {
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
            val containingFile = psiElement.containingFile
            if (!isCakeViewFile(settings, containingFile)) {
                return
            }
            val viewFile = containingFile.originalFile.virtualFile?.let {
                viewFileOf(settings, it)
            }
            val loaded = if (viewFile != null) {
                ViewHelperReceivers.loadedHelpers(psiElement.project, viewFile)
            } else {
                ConfiguredMemberService.loadedMembers(
                    psiElement.project,
                    viewType(settings).types,
                    setOf(MemberKind.HELPER),
                )
            }
            completionResultSet.completeFromLoadedMembers(loaded.members)

            // The view lazy loads any helper by name, so the convention list stays:
            val phpIndex = PhpIndex.getInstance(psiElement.project)
            val viewHelperClasses = phpIndex.viewHelperSubclasses(settings).filter {
                it.name.removeFromEnd("Helper", ignoreCase = true) !in loaded.members
            }
            completionResultSet.completeFromClasses(viewHelperClasses, "Helper")
        }
    }
}
