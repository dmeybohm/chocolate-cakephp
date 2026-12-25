package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.cake.AnchoredTemplateKey
import com.daveme.chocolateCakePHP.cake.controllerPathFromControllerFile
import com.daveme.chocolateCakePHP.cake.templateArgumentFromLiteral
import com.daveme.chocolateCakePHP.cake.templateKeysOf
import com.daveme.chocolateCakePHP.cake.templateNamesFromExpression
import com.daveme.chocolateCakePHP.cake.templateNamesOfClickedLiteral
import com.daveme.chocolateCakePHP.cake.templatePathSetterMethods
import com.daveme.chocolateCakePHP.core.Settings
import com.intellij.codeInsight.navigation.actions.GotoDeclarationHandler
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.DumbService
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.AssignmentExpression
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.ParameterList
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression
import com.jetbrains.php.lang.psi.elements.Variable

/**
 * Goes from a template name to its view file, in `$this->render('index')`, `$this->view = 'index'` and
 * `$this->viewBuilder()->setTemplate('index')`.
 */
class TemplateGotoDeclarationHandler : GotoDeclarationHandler {

    override fun getGotoDeclarationTargets(
        psiElement: PsiElement?,
        i: Int,
        editor: Editor
    ): Array<PsiElement>? {
        if (psiElement == null) {
            return PsiElement.EMPTY_ARRAY
        }
        if (DumbService.getInstance(psiElement.project).isDumb) {
            return PsiElement.EMPTY_ARRAY
        }
        val project = psiElement.project
        val settings = Settings.getInstance(project)
        if (!settings.enabled) {
            return PsiElement.EMPTY_ARRAY
        }

        val renderTargets = handleRenderCall(psiElement, settings)
        if (renderTargets != null) {
            return renderTargets
        }

        val viewFieldTargets = handleViewFieldAssignment(psiElement, settings)
        if (viewFieldTargets != null) {
            return viewFieldTargets
        }

        val viewBuilderTargets = handleViewBuilderCall(psiElement, settings)
        if (viewBuilderTargets != null) {
            return viewBuilderTargets
        }

        return PsiElement.EMPTY_ARRAY
    }

    private fun handleRenderCall(psiElement: PsiElement, settings: Settings): Array<PsiElement>? {
        // Pattern: $this->render('template_name')
        // The literal may sit inside a ternary / match / parentheses in the first parameter.
        val stringLiteral = psiElement.context as? StringLiteralExpression ?: return null
        val argument = templateArgumentFromLiteral(stringLiteral) ?: return null
        val parameterList = argument.parent as? ParameterList ?: return null
        val method = parameterList.parent as? MethodReference ?: return null
        if (ViewCallKind.of(method) != ViewCallKind.RENDER) {
            return null
        }
        if (parameterList.parameters.getOrNull(0) != argument) {
            return null
        }

        // Navigate to the branch that was clicked, not every branch
        val names = templateNamesOfClickedLiteral(stringLiteral, argument)
        navigateToViews(psiElement, settings, names, templatePathsBefore(method))
            ?.let { return it }

        // A view file rendering another view file:
        val project = psiElement.project
        val file = psiElement.containingFile.originalFile.virtualFile ?: return null
        return names.flatMap { name ->
            viewCallResolution(settings, file, ViewCallKind.RENDER, name)?.files(project).orEmpty()
        }.distinct().toTypedArray<PsiElement>()
    }

    private fun handleViewFieldAssignment(psiElement: PsiElement, settings: Settings): Array<PsiElement>? {
        // Pattern: $this->view = 'template_name'
        // The literal may sit inside a ternary / match / parentheses.
        val stringLiteral = psiElement.context as? StringLiteralExpression ?: return null
        val argument = templateArgumentFromLiteral(stringLiteral) ?: return null
        val assignment = argument.parent as? AssignmentExpression ?: return null
        if (assignment.value != argument) {
            return null
        }
        if (!isFieldOfThis(assignment.variable, "view")) {
            return null
        }

        // The property names no template in a cell:
        controllerPathFromControllerFile(psiElement.containingFile.virtualFile ?: return null) ?: return null

        return navigateToViews(
            psiElement,
            settings,
            templateNamesOfClickedLiteral(stringLiteral, argument),
            templatePathsOfContainingMethod(assignment),
        )
    }

    private fun handleViewBuilderCall(psiElement: PsiElement, settings: Settings): Array<PsiElement>? {
        // Patterns:
        // 1. $this->viewBuilder()->setTemplate('template_name')
        // 2. $this->viewBuilder()->setTemplatePath('path')->setTemplate('name')  (chained)
        // The literal may sit inside a ternary / match / parentheses.
        val stringLiteral = psiElement.context as? StringLiteralExpression ?: return null
        val argument = templateArgumentFromLiteral(stringLiteral) ?: return null
        val parameterList = argument.parent as? ParameterList ?: return null
        val methodRef = parameterList.parent as? MethodReference ?: return null

        val methodName = methodRef.name
        if (methodName != "setTemplate" && methodName !in templatePathSetterMethods) {
            return null
        }

        val receiverMethodRef = methodRef.classReference as? MethodReference ?: return null
        val receiverMethodName = receiverMethodRef.name

        // The path was clicked: $this->viewBuilder()->setTemplatePath('path')->setTemplate('name')
        if (methodName in templatePathSetterMethods && receiverMethodName == "viewBuilder") {
            val receiverVariable = receiverMethodRef.classReference as? Variable ?: return null
            if (receiverVariable.name != "this") return null

            val containingMethod = PsiTreeUtil.getParentOfType(
                methodRef,
                Method::class.java
            )
            val chainedSetTemplate = findChainedSetTemplate(methodRef, containingMethod)

            if (chainedSetTemplate != null) {
                // This is chained - navigate to the final view(s). The template may be a ternary / match.
                val templateName = chainedSetTemplate.parameterList?.parameters?.getOrNull(0)
                val templateValues = templateNamesFromExpression(templateName)
                if (templateValues.isEmpty()) return null
                // The clicked path is the only one, so a name is not looked up under the default path:
                return templateNamesOfClickedLiteral(stringLiteral, argument).flatMap { path ->
                    navigateToViews(psiElement, settings, templateValues, listOf(path)) { !it.anchor.fromDefaultPath }
                        ?.toList().orEmpty()
                }.distinct().toTypedArray()
            }

            // Standalone setTemplatePath - not supported for goto-declaration
            return null
        }

        if (methodName != "setTemplate" || !isCalledOnViewBuilder(methodRef)) {
            return null
        }

        return navigateToViews(
            psiElement,
            settings,
            templateNamesOfClickedLiteral(stringLiteral, argument),
            templatePathsOfContainingMethod(methodRef),
        )
    }

    /**
     * Find a setTemplate call that is chained with the given setTemplatePath call.
     *
     * Looks for: $this->viewBuilder()->setTemplatePath('path')->setTemplate('name')
     * where methodRef is the setTemplatePath call.
     */
    private fun findChainedSetTemplate(
        setTemplatePathRef: MethodReference,
        containingMethod: Method?
    ): MethodReference? {
        if (containingMethod == null) return null

        val allMethodRefs = PsiTreeUtil.findChildrenOfType(containingMethod, MethodReference::class.java)

        return allMethodRefs.find { methodRef ->
            if (methodRef.name != "setTemplate") return@find false

            val receiver = methodRef.classReference as? MethodReference ?: return@find false
            receiver == setTemplatePathRef
        }
    }

    /**
     * The files of the template names [names] given in a controller or cell, then their data views,
     * when the view builder can have any of [paths], or null outside both. Only the keys
     * [isLookedUp] accepts are looked up.
     */
    private fun navigateToViews(
        psiElement: PsiElement,
        settings: Settings,
        names: List<String>,
        paths: List<String>,
        isLookedUp: (AnchoredTemplateKey) -> Boolean = { true },
    ): Array<PsiElement>? {
        val containingFile = psiElement.containingFile
        val project = psiElement.project
        val lookup = ClassTemplateLookup.of(settings, containingFile) ?: return null
        val context = lookup.context(paths)
        val anchoredKeys = names.flatMap { templateKeysOf(it, context, settings) }.filter(isLookedUp)
        val resolutions = anchoredKeys.mapNotNull { lookup.resolution(it) } +
            anchoredKeys.flatMap { anchoredKey -> lookup.dataViewResolutions(anchoredKey).map { it.resolution } }
        return resolutions.flatMap { it.files(project) }
            .distinct()
            .toTypedArray()
    }
}
