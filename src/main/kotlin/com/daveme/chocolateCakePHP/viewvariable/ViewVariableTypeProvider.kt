package com.daveme.chocolateCakePHP.viewvariable

import com.daveme.chocolateCakePHP.cake.ViewFile
import com.daveme.chocolateCakePHP.cake.viewFileOf
import com.daveme.chocolateCakePHP.cake.viewType
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.substringOrNull
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.jetbrains.php.lang.psi.elements.PhpNamedElement
import com.jetbrains.php.lang.psi.elements.Variable
import com.jetbrains.php.lang.psi.resolve.types.PhpType
import com.jetbrains.php.lang.psi.resolve.types.PhpTypeProvider4

/**
 * What a variable signature says: the view file the variable is read in, and its name.
 */
private data class VariableSignatureParts(val viewFile: ViewFile, val variableName: String)

/**
 * Types `$this` in a template as its view, and any other variable, such as `$movies`, as what the
 * controllers and templates that render it set.
 */
class ViewVariableTypeProvider : PhpTypeProvider4 {

    companion object {
        private const val TYPE_PROVIDER_CHAR = '\u8313'
        private const val SEPARATOR = '\u8300'

        private fun variableSignature(viewFile: ViewFile, variableName: String): String =
            "#$TYPE_PROVIDER_CHAR${viewFile.encode(SEPARATOR)}$SEPARATOR$variableName"

        /**
         * The view file and the variable name of a signature [variableSignature] gave.
         */
        private fun variableSignatureParts(signature: String): VariableSignatureParts? {
            val encoded = signature.substringOrNull(2) ?: return null
            if (encoded.contains(TYPE_PROVIDER_CHAR)) {
                // ensure no recursion:
                return null
            }
            val viewFile = ViewFile.decode(encoded.substringBeforeLast(SEPARATOR), SEPARATOR) ?: return null
            return VariableSignatureParts(viewFile, encoded.substringAfterLast(SEPARATOR))
        }
    }

    override fun getKey(): Char = TYPE_PROVIDER_CHAR

    override fun getType(psiElement: PsiElement): PhpType? {
        if (psiElement !is Variable) {
            return null
        }
        val settings = Settings.getInstance(psiElement.project)
        if (!settings.enabled) {
            return null
        }
        val psiFile = psiElement.containingFile ?: return null
        val viewFile = viewFileOf(settings, psiFile) ?: return null

        if (psiElement.textMatches("\$this")) {
            return viewType(settings)
        }

        return PhpType().add(variableSignature(viewFile, psiElement.name))
    }

    override fun complete(
        expression: String,
        project: Project
    ): PhpType? {
        if (DumbService.getInstance(project).isDumb) {
            return null
        }

        val (viewFile, variableName) = variableSignatureParts(expression) ?: return null
        val settings = Settings.getInstance(project)
        if (!settings.enabled) {
            return null
        }

        val type = ViewVariableIndexService.lookupVariableTypeFromViewPathInSmartReadAction(
            settings,
            viewFile,
            variableName
        )
        return type.takeUnless { it.isEmpty }
    }

    // We use the default signature processor exclusively:
    override fun getBySignature(
        expression: String,
        visited: Set<String>,
        depth: Int,
        project: Project
    ): Collection<PhpNamedElement> = emptyList()
}
