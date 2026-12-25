package com.daveme.chocolateCakePHP.viewhelper

import com.daveme.chocolateCakePHP.cake.viewHelperTypeFromFieldName
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.startsWithUppercaseCharacter
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.jetbrains.php.lang.psi.elements.FieldReference
import com.jetbrains.php.lang.psi.elements.PhpNamedElement
import com.jetbrains.php.lang.psi.resolve.types.PhpType
import com.jetbrains.php.lang.psi.resolve.types.PhpTypeProvider4

// $this->Html in a template, from ViewHelperInViewTypeProvider:
private const val VIEW_HELPER_IN_VIEW_SIGNATURE = "#${ViewHelperInViewTypeProvider.TYPE_PROVIDER_CHAR}"

/**
 * What a nested helper signature says: the class of the helper it is read from, and the name of
 * the field.
 */
private data class NestedHelperSignatureParts(val receiverClass: String, val fieldName: String)

/**
 * Types the helpers read from another helper, such as `$this->Html` inside a helper class or
 * `$this->Form->Html` in a template.
 */
class ViewHelperInViewHelperTypeProvider : PhpTypeProvider4 {

    companion object {
        private const val TYPE_PROVIDER_CHAR = '\u8314'

        private fun helperSignature(receiverClass: String, fieldName: String): String =
            "#$TYPE_PROVIDER_CHAR$receiverClass$TYPE_PROVIDER_CHAR$fieldName"

        /**
         * The receiver class and the field name of a signature [helperSignature] gave.
         */
        private fun helperSignatureParts(signature: String): NestedHelperSignatureParts? {
            val receiverClass = signature.substring(2).substringBefore(TYPE_PROVIDER_CHAR)
            val fieldName = signature.substring(2).substringAfter(TYPE_PROVIDER_CHAR, "")
            if (receiverClass.isEmpty() || fieldName.isEmpty()) {
                return null
            }
            return NestedHelperSignatureParts(receiverClass, fieldName)
        }
    }

    override fun getKey(): Char = TYPE_PROVIDER_CHAR

    override fun complete(expression: String, project: Project): PhpType? {
        if (DumbService.getInstance(project).isDumb) {
            return null
        }
        val (receiverClass, fieldName) = helperSignatureParts(expression) ?: return null
        val settings = Settings.getInstance(project)
        return configuredHelperType(settings, listOf(receiverClass), fieldName)
    }

    override fun getType(psiElement: PsiElement): PhpType? {
        if (psiElement !is FieldReference) {
            return null
        }
        val settings = Settings.getInstance(psiElement.project)
        if (!settings.enabled) {
            return null
        }
        val classReference = psiElement.classReference ?: return null
        val referenceType = classReference.type
        val knownType = referenceType.filterUnknown()

        val fieldReferenceName = psiElement.name ?: return null
        if (!fieldReferenceName.startsWithUppercaseCharacter()) {
            return null
        }
        // Each helper the receiver may be is resolved against its own configured helpers:
        val result = PhpType()
        for (type in knownType.types) {
            if (!type.contains("Helper") && !type.startsWith(VIEW_HELPER_IN_VIEW_SIGNATURE)) {
                continue
            }
            if (type.startsWith("\\")) {
                // Defer lookup to complete() to consult the helpers the helper loads.
                result.add(helperSignature(type, fieldReferenceName))
            } else {
                result.add(viewHelperTypeFromFieldName(settings, fieldReferenceName))
            }
        }
        return if (result.isEmpty) null else result
    }

    // We use the default signature processor exclusively:
    override fun getBySignature(
        expression: String,
        visited: Set<String>,
        depth: Int,
        project: Project
    ): Collection<PhpNamedElement> = emptyList()
}
