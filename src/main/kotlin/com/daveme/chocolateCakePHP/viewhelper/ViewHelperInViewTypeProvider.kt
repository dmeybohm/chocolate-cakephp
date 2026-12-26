package com.daveme.chocolateCakePHP.viewhelper

import com.daveme.chocolateCakePHP.cake.ViewFile
import com.daveme.chocolateCakePHP.cake.viewFileOf
import com.daveme.chocolateCakePHP.cake.viewHelperTypeFromFieldName
import com.daveme.chocolateCakePHP.cake.viewType
import com.daveme.chocolateCakePHP.configuredmember.ConfiguredMemberService
import com.daveme.chocolateCakePHP.configuredmember.MemberKind
import com.daveme.chocolateCakePHP.configuredmember.MemberTypeResult
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.startsWithUppercaseCharacter
import com.daveme.chocolateCakePHP.core.substringOrNull
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.jetbrains.php.lang.psi.elements.FieldReference
import com.jetbrains.php.lang.psi.elements.PhpNamedElement
import com.jetbrains.php.lang.psi.resolve.types.PhpType
import com.jetbrains.php.lang.psi.resolve.types.PhpTypeProvider4

/**
 * What a helper signature says: the view file the helper is read in, and the name of the field.
 */
private data class ViewHelperSignatureParts(val viewFile: ViewFile, val fieldName: String)

/**
 * Types the helpers read from a template's view, such as `$this->Html` in `templates/Movies/index.php`.
 */
class ViewHelperInViewTypeProvider : PhpTypeProvider4 {

    companion object {
        const val TYPE_PROVIDER_CHAR = '\u8315'
        private const val VIEW_FILE_PREFIX = "#${TYPE_PROVIDER_CHAR}v"

        private fun helperSignature(viewFile: ViewFile, fieldName: String): String =
            VIEW_FILE_PREFIX + viewFile.encode(TYPE_PROVIDER_CHAR) + TYPE_PROVIDER_CHAR + fieldName

        /**
         * The view file and the field name of a signature [helperSignature] gave.
         */
        private fun helperSignatureParts(signature: String): ViewHelperSignatureParts? {
            val encoded = signature.removePrefix(VIEW_FILE_PREFIX)
            val viewFile = ViewFile.decode(encoded.substringBeforeLast(TYPE_PROVIDER_CHAR), TYPE_PROVIDER_CHAR)
                ?: return null
            val fieldName = encoded.substringAfterLast(TYPE_PROVIDER_CHAR, "").ifEmpty { return null }
            return ViewHelperSignatureParts(viewFile, fieldName)
        }
    }

    override fun getKey(): Char = TYPE_PROVIDER_CHAR

    override fun complete(expression: String, project: Project): PhpType? {
        if (DumbService.getInstance(project).isDumb) {
            return null
        }
        val signature = expression.substringOrNull(2) ?: return null
        val settings = Settings.getInstance(project)
        if (!settings.enabled) {
            return null
        }
        if (expression.startsWith(VIEW_FILE_PREFIX)) {
            val (viewFile, fieldName) = helperSignatureParts(expression) ?: return null
            // A view loads any helper by name, so one its receivers do not load keeps its convention type:
            return withConventionType(
                settings,
                ViewHelperReceivers.helperMemberType(project, viewFile, fieldName),
                fieldName,
            )
        }
        return configuredHelperType(settings, viewType(settings).types, signature)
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
        val viewFile = viewFileOf(settings, psiElement.containingFile) ?: return null
        // A view's helpers can depend on what renders it, so the signature carries the view
        // file for complete() to find its receivers:
        return PhpType().add(helperSignature(viewFile, fieldReferenceName))
    }

    override fun getBySignature(
        expression: String,
        visited: Set<String>,
        depth: Int,
        project: Project
    ): Collection<PhpNamedElement>? = null
}

/**
 * The type of helper property [fieldName] on receivers of type [receiverClasses]: the helpers
 * they load, plus the helpers by convention unless an initialize load determined the type.
 */
fun configuredHelperType(
    settings: Settings,
    receiverClasses: Collection<String>,
    fieldName: String
): PhpType = withConventionType(
    settings,
    ConfiguredMemberService.memberType(settings.project, receiverClasses, setOf(MemberKind.HELPER), fieldName),
    fieldName,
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
