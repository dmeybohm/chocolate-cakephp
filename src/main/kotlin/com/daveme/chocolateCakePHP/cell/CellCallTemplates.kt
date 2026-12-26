package com.daveme.chocolateCakePHP.cell

import com.daveme.chocolateCakePHP.cake.CellName
import com.daveme.chocolateCakePHP.cake.camelCaseToUnderscore
import com.daveme.chocolateCakePHP.cake.renderedTemplateName
import com.daveme.chocolateCakePHP.cake.resolveTemplateKey
import com.daveme.chocolateCakePHP.cake.templateNamesFromExpression
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.laterUsesOfAssignedVariable
import com.intellij.psi.PsiElement
import com.jetbrains.php.lang.psi.elements.MethodReference

/**
 * The template key a cell's `render()` reaches with [name], with the cell templates in
 * [cellDir], or null when the name reaches none.
 */
fun cellRenderTemplateKey(settings: Settings, cellDir: String, cellName: CellName, name: String): String? {
    val template = renderedTemplateName(settings, name)
    if (template.isEmpty() || template.startsWith("/")) {
        return null
    }
    return resolveTemplateKey("$cellDir/${cellName.name}/$template")
}

/**
 * The templates a `cell()` call renders: the names given to `render()` on its result, and whether
 * the template of the cell's action is rendered too.
 */
data class CellCallTemplates(val renderedNames: List<String>, val rendersActionTemplate: Boolean) {

    /**
     * The template keys this call renders for [cellName], with its cell templates in
     * [cellDir], the rendered names first. [actionTemplateKeys] gives the keys of the
     * action's templates, or nothing when it does not know them.
     */
    fun templateKeys(
        settings: Settings,
        cellDir: String,
        cellName: CellName,
        actionTemplateKeys: () -> List<String>,
    ): List<String> {
        val rendered = renderedNames.mapNotNull { cellRenderTemplateKey(settings, cellDir, cellName, it) }
        val action = if (rendersActionTemplate) {
            actionTemplateKeys().ifEmpty {
                listOf("$cellDir/${cellName.name}/${cellName.actionOrDefault.camelCaseToUnderscore()}")
            }
        } else {
            emptyList()
        }
        return (rendered + action).distinct()
    }

    companion object {
        /**
         * The templates [cellCall] renders: through a `render()` chained on it, or through
         * `render()` on the variable it is assigned to.
         */
        fun of(cellCall: MethodReference): CellCallTemplates {
            val chained = renderOf(cellCall)
            val uses = if (chained != null) emptyList() else laterUsesOfAssignedVariable(cellCall.node).orEmpty()
            val renders = listOfNotNull(chained) + uses.mapNotNull { renderOf(it.psi) }
            val names = renders.map { templateNamesFromExpression(it.parameters.firstOrNull()) }
            // A render() with no name, or a use of the variable that is no render(), renders the
            // action's template:
            val rendersActionTemplate = renders.isEmpty() || renders.size < uses.size || names.any { it.isEmpty() }
            return CellCallTemplates(names.flatten().distinct(), rendersActionTemplate)
        }
    }
}

private fun renderOf(receiver: PsiElement): MethodReference? {
    val render = receiver.parent as? MethodReference ?: return null
    return render.takeIf { it.classReference == receiver && it.name.equals("render", ignoreCase = true) }
}
