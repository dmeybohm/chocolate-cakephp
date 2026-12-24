package com.daveme.chocolateCakePHP.view.helper

import com.daveme.chocolateCakePHP.cake.viewHelperTypeFromFieldName
import com.daveme.chocolateCakePHP.cake.viewType
import com.daveme.chocolateCakePHP.configuredmember.ConfiguredMemberService
import com.daveme.chocolateCakePHP.configuredmember.MemberKind
import com.daveme.chocolateCakePHP.configuredmember.MemberTypeResult
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.startsWithUppercaseCharacter
import com.daveme.chocolateCakePHP.core.substringOrNull
import com.daveme.chocolateCakePHP.view.template.ViewFile
import com.daveme.chocolateCakePHP.view.template.viewFileOf
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.jetbrains.php.lang.psi.elements.FieldReference
import com.jetbrains.php.lang.psi.elements.PhpNamedElement
import com.jetbrains.php.lang.psi.resolve.types.PhpType
import com.jetbrains.php.lang.psi.resolve.types.PhpTypeProvider4

class ViewHelperInViewTypeProvider : PhpTypeProvider4 {

    companion object {
        private const val VIEW_FILE_MARKER = 'v'
    }

    override fun getKey(): Char {
        return '茕'
    }

    override fun complete(expression: String, project: Project): PhpType? {
        if (DumbService.getInstance(project).isDumb) {
            return null
        }
        val signature = expression.substringOrNull(2) ?: return null
        val settings = Settings.getInstance(project)
        if (!settings.enabled) {
            return null
        }
        if (signature.firstOrNull() == VIEW_FILE_MARKER) {
            val viewFile = ViewFile.decode(signature.substring(1).substringBeforeLast(key), key)
                ?: return null
            val fieldName = signature.substringAfterLast(key, "").ifEmpty { return null }
            // A view loads any helper by name, so one its receivers do not load keeps its convention type:
            return withConventionType(
                settings, ViewHelperReceivers.helperMemberType(project, viewFile, fieldName), fieldName
            )
        }
        return configuredHelperType(project, settings, viewType(settings).types, signature)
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
        val fieldReferenceName = psiElement.name ?: return null
        if (!fieldReferenceName.startsWithUppercaseCharacter()) {
            return null
        }
        if (!classReference.textMatches("\$this")) {
            return null
        }
        val viewFile = viewFileOf(psiElement.project, settings, psiElement.containingFile) ?: return null
        // A view's helpers can depend on what renders it, so the signature carries the view
        // file for complete() to find its receivers:
        return PhpType().add(
            "#" + getKey() + VIEW_FILE_MARKER + viewFile.encode(getKey()) +
                    getKey() + fieldReferenceName
        )
    }

    override fun getBySignature(s: String, set: Set<String>, i: Int, project: Project): Collection<PhpNamedElement>? {
        return null
    }
}

/**
 * The type of helper property [fieldName] on receivers of type [receiverClasses]: the helpers
 * they load, plus the helpers by convention unless an initialize load determined the type.
 */
fun configuredHelperType(
    project: Project,
    settings: Settings,
    receiverClasses: Collection<String>,
    fieldName: String
): PhpType = withConventionType(
    settings,
    ConfiguredMemberService.memberType(project, receiverClasses, setOf(MemberKind.HELPER), fieldName),
    fieldName
)

private fun withConventionType(settings: Settings, configured: MemberTypeResult?, fieldName: String): PhpType {
    val result = PhpType()
    if (configured != null) {
        result.add(configured.type)
    }
    if (configured == null || !configured.hasInitializeLoad) {
        result.add(viewHelperTypeFromFieldName(settings, fieldName))
    }
    return result
}
