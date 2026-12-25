package com.daveme.chocolateCakePHP.controller

import com.daveme.chocolateCakePHP.cake.componentFieldClassesFromFieldName
import com.daveme.chocolateCakePHP.cake.isAnyControllerClass
import com.daveme.chocolateCakePHP.cake.isAnyTableClass
import com.daveme.chocolateCakePHP.cake.isCakeTwoModel
import com.daveme.chocolateCakePHP.cake.modelFieldClassesFromFieldName
import com.daveme.chocolateCakePHP.configuredmember.ConfiguredMemberService
import com.daveme.chocolateCakePHP.configuredmember.MemberKind
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.lookupCompleteType
import com.intellij.codeInsight.navigation.actions.GotoDeclarationHandler
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.DumbService
import com.intellij.patterns.PlatformPatterns
import com.intellij.psi.PsiElement
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.FieldReference

/**
 * Goes from a component, table or model read as a field, such as `$this->Flash` or
 * `$this->Movies->Articles`, to its class.
 */
class ControllerFieldGotoDeclarationHandler : GotoDeclarationHandler {

    override fun getGotoDeclarationTargets(psiElement: PsiElement?, i: Int, editor: Editor): Array<PsiElement>? {
        if (psiElement == null) {
            return PsiElement.EMPTY_ARRAY
        }
        if (DumbService.getInstance(psiElement.project).isDumb) {
            return PsiElement.EMPTY_ARRAY
        }
        if (!PlatformPatterns.psiElement().withParent(FieldReference::class.java).accepts(psiElement)) {
            return PsiElement.EMPTY_ARRAY
        }
        val settings = Settings.getInstance(psiElement.project)
        if (!settings.enabled) {
            return PsiElement.EMPTY_ARRAY
        }

        val parent = psiElement.parent ?: return PsiElement.EMPTY_ARRAY
        val fieldReference = parent as FieldReference
        val fieldName = fieldReference.name ?: return PsiElement.EMPTY_ARRAY
        val project = psiElement.project
        val phpIndex = PhpIndex.getInstance(project)

        val receiverTypes = fieldReference.classReference?.type
            ?.lookupCompleteType(project, phpIndex, null)
            ?.types
            ?.filter { it.startsWith("\\") }
            .orEmpty()
        val controllerTypes = receiverTypes.filter { it.isAnyControllerClass() }
        val tableTypes = receiverTypes.filter {
            it.isAnyTableClass() || (settings.cakeTwoEnabled && phpIndex.isCakeTwoModel(it))
        }
        val configured = when {
            controllerTypes.isNotEmpty() -> ConfiguredMemberService.memberType(
                project,
                controllerTypes,
                setOf(MemberKind.COMPONENT, MemberKind.TABLE),
                fieldName,
            )
            tableTypes.isNotEmpty() -> ConfiguredMemberService.memberType(
                project,
                tableTypes,
                setOf(MemberKind.ASSOCIATION),
                fieldName,
            )
            else -> null
        }

        val result = configured?.classes.orEmpty().toMutableList()
        if (configured == null || !configured.hasInitializeLoad) {
            val excludedKinds = configured?.excludedKinds.orEmpty()
            if (MemberKind.COMPONENT !in excludedKinds) {
                result += phpIndex.componentFieldClassesFromFieldName(settings, fieldName)
            }
            if (MemberKind.TABLE !in excludedKinds) {
                result += phpIndex.modelFieldClassesFromFieldName(settings, fieldName)
            }
        }
        return result.distinct().toTypedArray()
    }
}
