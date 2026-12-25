package com.daveme.chocolateCakePHP.controller

import com.daveme.chocolateCakePHP.cake.componentSubclasses
import com.daveme.chocolateCakePHP.cake.isAnyControllerClass
import com.daveme.chocolateCakePHP.configuredmember.ConfiguredMemberService
import com.daveme.chocolateCakePHP.configuredmember.MemberKind
import com.daveme.chocolateCakePHP.configuredmember.completeFromLoadedMembers
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.allAncestorTypesFromFQNs
import com.daveme.chocolateCakePHP.core.completeFromClasses
import com.daveme.chocolateCakePHP.core.lookupCompleteType
import com.daveme.chocolateCakePHP.core.removeFromEnd
import com.intellij.codeInsight.completion.CompletionContributor
import com.intellij.codeInsight.completion.CompletionParameters
import com.intellij.codeInsight.completion.CompletionProvider
import com.intellij.codeInsight.completion.CompletionResultSet
import com.intellij.codeInsight.completion.CompletionType
import com.intellij.openapi.project.DumbService
import com.intellij.patterns.PlatformPatterns
import com.intellij.psi.impl.source.tree.LeafPsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.ProcessingContext
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.FieldReference
import com.jetbrains.php.lang.psi.elements.Variable

/**
 * Completes the components of a controller, such as `$this->Flash`.
 */
class ControllerComponentCompletionContributor : CompletionContributor() {
    init {
        val fieldInControllerPattern = PlatformPatterns.psiElement(LeafPsiElement::class.java)
            .withParent(
                PlatformPatterns.psiElement(FieldReference::class.java)
                    .with(ControllerFieldPattern)
            )

        extend(
            CompletionType.BASIC,
            fieldInControllerPattern,
            ControllerCompletionProvider()
        )
        extend(
            CompletionType.SMART,
            fieldInControllerPattern,
            ControllerCompletionProvider()
        )
    }

    private class ControllerCompletionProvider : CompletionProvider<CompletionParameters>() {

        override fun addCompletions(
            completionParameters: CompletionParameters,
            processingContext: ProcessingContext,
            completionResultSet: CompletionResultSet
        ) {
            val fieldReference = PsiTreeUtil.getParentOfType(
                completionParameters.position,
                FieldReference::class.java
            ) ?: return

            if (DumbService.getInstance(fieldReference.project).isDumb) {
                return
            }

            val settings =
                Settings.getInstance(fieldReference.project)
            if (!settings.enabled) {
                return
            }

            directLookup(settings, completionResultSet, fieldReference)
        }

        private fun directLookup(
            settings: Settings,
            completionResultSet: CompletionResultSet,
            fieldReference: FieldReference,
        ) {
            val classReference = fieldReference.classReference ?: return
            if (classReference !is Variable) {
                return
            }
            val type = classReference.type.lookupCompleteType(classReference.project, null)

            val controllerClassNames = type.types.filter { it.isAnyControllerClass() }
            if (controllerClassNames.isNotEmpty()) {
                val phpIndex = PhpIndex.getInstance(fieldReference.project)
                val containingClasses = phpIndex.allAncestorTypesFromFQNs(controllerClassNames)

                val loaded = ConfiguredMemberService.loadedMembers(
                    fieldReference.project,
                    controllerClassNames,
                    setOf(MemberKind.COMPONENT)
                )
                completionResultSet.completeFromLoadedMembers(loaded.members, containingClasses)
                if (MemberKind.COMPONENT in loaded.initializeKinds) {
                    return
                }

                val componentSubclasses = phpIndex.componentSubclasses(settings).filter {
                    it.name.removeFromEnd("Component", ignoreCase = true) !in loaded.members
                }
                completionResultSet.completeFromClasses(
                    componentSubclasses,
                    removeFromEnd = "Component",
                    containingClasses = containingClasses
                )
            }
        }
    }
}
