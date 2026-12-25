package com.daveme.chocolateCakePHP.controller

import com.daveme.chocolateCakePHP.cake.componentFieldClassesFromFieldName
import com.daveme.chocolateCakePHP.cake.viewHelperClassesFromFieldName
import com.daveme.chocolateCakePHP.configuredmember.ConfiguredMemberService
import com.daveme.chocolateCakePHP.configuredmember.ConfiguredNamePosition
import com.daveme.chocolateCakePHP.configuredmember.ConfiguredNameSource
import com.daveme.chocolateCakePHP.configuredmember.MemberKind
import com.daveme.chocolateCakePHP.configuredmember.configuredNamePosition
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.findParentWithClass
import com.intellij.codeInsight.navigation.actions.GotoDeclarationHandler
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.DumbService
import com.intellij.patterns.PlatformPatterns
import com.intellij.psi.PsiElement
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.PhpLanguage
import com.jetbrains.php.lang.psi.elements.Field
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

/**
 * Goes from a name that configures a member, such as the one in `$this->loadComponent('Flash')` or in
 * the `$components` and `$helpers` properties, to the class it loads.
 */
class ControllerComponentsGotoDeclarationHandler : GotoDeclarationHandler {

    override fun getGotoDeclarationTargets(psiElement: PsiElement?, i: Int, editor: Editor): Array<PsiElement>? {
        if (psiElement == null) {
            return PsiElement.EMPTY_ARRAY
        }
        if (DumbService.getInstance(psiElement.project).isDumb) {
            return PsiElement.EMPTY_ARRAY
        }
        val settings = Settings.getInstance(psiElement.project)
        if (!settings.enabled) {
            return PsiElement.EMPTY_ARRAY
        }
        if (!PlatformPatterns
                .psiElement(StringLiteralExpression::class.java)
                .withLanguage(PhpLanguage.INSTANCE)
                .accepts(psiElement.context)
        ) {
            return PsiElement.EMPTY_ARRAY
        }
        val literal = psiElement.context as StringLiteralExpression
        val position = configuredNamePosition(literal)
        if (position != null) {
            val targets = if (position.source == ConfiguredNameSource.PROPERTY_ARRAY &&
                position.kind != MemberKind.ASSOCIATION
            ) {
                propertyArrayTargets(position)
            } else {
                ConfiguredMemberService.loadClasses(psiElement.project, position.load).toTypedArray<PsiElement>()
            }
            if (targets != null) {
                return targets
            }
        }

        val field = findParentWithClass(psiElement, Field::class.java) as Field? ?: return PsiElement.EMPTY_ARRAY
        val phpIndex = PhpIndex.getInstance(psiElement.project)

        // PhpStorm already has completion based on strings that contain class names, so
        // we only need to check for the components and helpers properties:
        return when {
            field.textMatches("\$components") ->
                phpIndex.componentFieldClassesFromFieldName(settings, psiElement.text).toTypedArray()

            field.textMatches("\$helpers") ->
                phpIndex.viewHelperClassesFromFieldName(settings, psiElement.text).toTypedArray()

            else ->
                PsiElement.EMPTY_ARRAY
        }
    }

    // The classes a configuring property array entry loads, resolved against the declaring class.
    private fun propertyArrayTargets(position: ConfiguredNamePosition): Array<PsiElement>? {
        val field = position.field ?: return null
        val phpClass = field.containingClass ?: return null
        return ConfiguredMemberService.memberType(
            field.project,
            listOf(phpClass.fqn),
            setOf(position.kind),
            position.load.alias
        )?.classes?.takeIf { it.isNotEmpty() }?.toTypedArray()
    }
}
