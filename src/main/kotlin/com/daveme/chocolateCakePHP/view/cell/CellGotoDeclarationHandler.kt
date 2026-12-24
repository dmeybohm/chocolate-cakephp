package com.daveme.chocolateCakePHP.view.cell

import com.daveme.chocolateCakePHP.cake.cellClassFqn
import com.daveme.chocolateCakePHP.cake.cellDirName
import com.daveme.chocolateCakePHP.cake.parseCellName
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.findPluginConfigByName
import com.daveme.chocolateCakePHP.core.plainContents
import com.daveme.chocolateCakePHP.view.template.cellCallResolution
import com.daveme.chocolateCakePHP.view.template.isInConcatenation
import com.daveme.chocolateCakePHP.view.template.outsideViewResolution
import com.daveme.chocolateCakePHP.view.template.renderedTemplateName
import com.daveme.chocolateCakePHP.view.template.templateArgumentFromLiteral
import com.daveme.chocolateCakePHP.view.template.templateNamesFromExpression
import com.daveme.chocolateCakePHP.view.template.viewFileOf
import com.intellij.codeInsight.navigation.actions.GotoDeclarationHandler
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.DumbService
import com.intellij.psi.PsiElement
import com.intellij.util.ProcessingContext
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.ParameterList
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

class CellGotoDeclarationHandler : GotoDeclarationHandler {

    override fun getGotoDeclarationTargets(psiElement: PsiElement?, i: Int, editor: Editor): Array<PsiElement>? {
        if (psiElement == null) {
            return PsiElement.EMPTY_ARRAY
        }
        if (DumbService.getInstance(psiElement.project).isDumb) {
            return PsiElement.EMPTY_ARRAY
        }
        val project = psiElement.project
        val settings = Settings.getInstance(project)
        if (!settings.cakeThreeOrLaterEnabled) {
            return PsiElement.EMPTY_ARRAY
        }

        val stringLiteral = psiElement.context as? StringLiteralExpression ?: return PsiElement.EMPTY_ARRAY
        val argument = templateArgumentFromLiteral(stringLiteral) ?: return PsiElement.EMPTY_ARRAY
        val parameterList = argument.parent as? ParameterList ?: return PsiElement.EMPTY_ARRAY
        val methodRef = parameterList.parent as? MethodReference ?: return PsiElement.EMPTY_ARRAY
        if (parameterList.parameters.getOrNull(0) != argument) {
            return PsiElement.EMPTY_ARRAY
        }
        if (isInConcatenation(stringLiteral, argument)) {
            return PsiElement.EMPTY_ARRAY
        }
        val contents = stringLiteral.plainContents() ?: return PsiElement.EMPTY_ARRAY
        if (methodRef.name.equals("render", ignoreCase = true)) {
            return cellTemplateTargets(settings, psiElement, methodRef, contents)
        }
        if (!CellMethodPattern.accepts(methodRef, ProcessingContext())) {
            return PsiElement.EMPTY_ARRAY
        }

        val cellName = parseCellName(contents) ?: return PsiElement.EMPTY_ARRAY
        val classes = PhpIndex.getInstance(project).getClassesByFQN(cellClassFqn(settings, cellName))
        val action = cellName.action
        if (action != null) {
            val methods = classes.mapNotNull { it.findMethodByName(action) }
            if (methods.isNotEmpty()) {
                return methods.toTypedArray()
            }
        }
        return classes.toTypedArray()
    }

    // $this->cell('Inventory')->render('compact'), or render() on a variable assigned a cell()
    private fun cellTemplateTargets(
        settings: Settings,
        psiElement: PsiElement,
        renderRef: MethodReference,
        template: String,
    ): Array<PsiElement> {
        val cellNames = cellCallsFromReceiver(renderRef.classReference)
            .flatMap { templateNamesFromExpression(it.parameterList?.parameters?.getOrNull(0)) }
            .mapNotNull { parseCellName(it) }
            .distinct()
        if (cellNames.isEmpty()) {
            return PsiElement.EMPTY_ARRAY
        }
        val project = psiElement.project
        val file = psiElement.containingFile?.originalFile?.virtualFile ?: return PsiElement.EMPTY_ARRAY
        val cellDirectory = viewFileOf(project, settings, file)?.conventions?.cellDirectory
        if (cellDirectory != null) {
            return cellNames.flatMap { cellName ->
                val key = cellRenderTemplateKey(cellDirectory, cellName, template, settings) ?: return@flatMap emptyList()
                cellCallResolution(project, settings, file, cellName, key)?.files(project).orEmpty()
            }.distinct().toTypedArray()
        }
        // Outside a view file, such as in a helper:
        val containingFile = psiElement.containingFile ?: return PsiElement.EMPTY_ARRAY
        val renderedTemplate = renderedTemplateName(template, settings)
        return cellNames.flatMap { cellName ->
            val plugin = cellName.plugin?.takeIf { settings.findPluginConfigByName(it) != null }
            outsideViewResolution(project, settings, containingFile, plugin) {
                "${it.cellDirName}/${cellName.name}/$renderedTemplate"
            }?.files(project).orEmpty()
        }.distinct().toTypedArray()
    }

    override fun getActionText(dataContext: DataContext): String? = null
}
