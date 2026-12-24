package com.daveme.chocolateCakePHP.view.cell

import com.daveme.chocolateCakePHP.cake.CellName
import com.daveme.chocolateCakePHP.cake.camelCaseToUnderscore
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.laterUsesOfAssignedVariable
import com.daveme.chocolateCakePHP.view.template.renderedTemplateName
import com.daveme.chocolateCakePHP.view.template.resolveTemplateKey
import com.daveme.chocolateCakePHP.view.template.templateNamesFromExpression
import com.intellij.psi.PsiElement
import com.jetbrains.php.lang.psi.elements.MethodReference

/**
 * The template key a cell's `render()` reaches with [name], with the cell templates in
 * [cellDirectory], or null when the name reaches none.
 */
fun cellRenderTemplateKey(cellDirectory: String, cellName: CellName, name: String, settings: Settings): String? {
    val template = renderedTemplateName(name, settings)
    if (template.isEmpty() || template.startsWith("/")) {
        return null
    }
    return resolveTemplateKey("$cellDirectory/${cellName.name}/$template")
}

/**
 * The templates a `cell()` call renders: the names given to `render()` on its result, and whether
 * the template of the cell's action is rendered too.
 */
data class CellCallTemplates(val renderedNames: List<String>, val rendersActionTemplate: Boolean) {

    /**
     * The template keys this call renders for [cellName], with its cell templates in
     * [cellDirectory], the rendered names first. [actionTemplateKeys] gives the keys of the
     * action's templates, or nothing when it does not know them.
     */
    fun templateKeys(
        cellDirectory: String,
        cellName: CellName,
        settings: Settings,
        actionTemplateKeys: () -> List<String>,
    ): List<String> {
        val rendered = renderedNames.mapNotNull { cellRenderTemplateKey(cellDirectory, cellName, it, settings) }
        val action = if (rendersActionTemplate)
            actionTemplateKeys().ifEmpty {
                listOf("$cellDirectory/${cellName.name}/${cellName.actionOrDefault.camelCaseToUnderscore()}")
            }
        else
            emptyList()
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

        private fun renderOf(receiver: PsiElement): MethodReference? {
            val render = receiver.parent as? MethodReference ?: return null
            return render.takeIf { it.classReference == receiver && it.name.equals("render", ignoreCase = true) }
        }
    }
}
