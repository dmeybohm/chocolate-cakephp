package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.*
import com.daveme.chocolateCakePHP.cake.*
import com.intellij.codeInsight.navigation.actions.GotoDeclarationHandler
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.DumbService
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.ProcessingContext
import com.jetbrains.php.lang.psi.elements.AssignmentExpression
import com.jetbrains.php.lang.psi.elements.FieldReference
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.ParameterList
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression
import com.jetbrains.php.lang.psi.elements.Variable

class TemplateGotoDeclarationHandler : GotoDeclarationHandler {

    /**
     * The template names CakePHP looks up for [name] given in code, when the view builder can have
     * any of [paths], each with the plugin it is looked up in. Whether the name has a plugin
     * prefix is decided from the name as given, before its case is converted.
     */
    private fun templateLookups(name: String, paths: List<String>, settings: Settings): List<PluginLookupResult> {
        val prefix = settings.pluginPrefixOf(name)
            ?: return templateNamesUnderPaths(inflectedTemplateName(name), paths).map { PluginLookupResult.NoPlugin(it) }
        return listOf(PluginLookupResult.PluginFound(inflectedTemplateName(prefix.rest), prefix.config))
    }

    /**
     * Resolves template view paths, handling plugin-prefixed paths.
     *
     * @param result The template path, and the plugin it is looked up in
     * @param settings Plugin settings
     * @param controllerPath The controller path for non-plugin lookups
     * @param allTemplatesPaths All available template paths
     * @return The resolution, or null if the path names a plugin with no template paths
     */
    private fun resolveTemplateViewPaths(
        result: PluginLookupResult,
        settings: Settings,
        controllerPath: ControllerPath,
        allTemplatesPaths: AllTemplatePaths
    ): TemplatePathResolution? {
        val allViewPaths = when (result) {
            is PluginLookupResult.PluginFound -> {
                val pluginActionName = actionNameFromPath(result.resourcePath)
                val pluginActionNames = ActionNames(defaultActionName = pluginActionName)
                allViewPathsFromPluginTemplate(
                    allTemplatesPaths, settings, pluginActionNames, result.pluginConfig, convertDefaultCase = false
                )
                    ?: return null
            }
            is PluginLookupResult.NoPlugin -> {
                val actionNames = ActionNames(defaultActionName = actionNameFromPath(result.originalPath))
                allViewPathsFromController(
                    controllerPath, allTemplatesPaths, settings, actionNames, convertDefaultCase = false
                )
            }
        }
        return TemplatePathResolution(allViewPaths, result)
    }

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

        // Try to handle $this->render() calls
        val renderTargets = handleRenderCall(psiElement, settings)
        if (renderTargets != null) {
            return renderTargets
        }

        // Try to handle $this->view = 'template' assignments (CakePHP 2)
        val viewFieldTargets = handleViewFieldAssignment(psiElement, settings)
        if (viewFieldTargets != null) {
            return viewFieldTargets
        }

        // Try to handle $this->viewBuilder()->setTemplate() (CakePHP 3+)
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
        if (!RenderMethodPattern.accepts(method, ProcessingContext())) {
            return null
        }
        if (parameterList.parameters.getOrNull(0) != argument) {
            return null
        }

        // Navigate to the branch that was clicked, not every branch
        val names = templateNamesOfClickedLiteral(stringLiteral, argument)
        val paths = templatePathsBefore(method)
        val lookups = names.flatMap { templateLookups(it, paths, settings) }
        navigateToViews(psiElement, settings, lookups)
            ?.let { return it }

        // A view file rendering another view file:
        val project = psiElement.project
        val file = psiElement.containingFile.originalFile.virtualFile ?: return null
        return names.flatMap { name ->
            viewCallResolution(project, settings, file, "render", name)?.files(project).orEmpty()
        }.distinct().toTypedArray<PsiElement>()
    }

    private fun handleViewFieldAssignment(psiElement: PsiElement, settings: Settings): Array<PsiElement>? {
        // Pattern: $this->view = 'template_name'
        // We want to match when clicking on the string literal in the assignment.
        // The literal may sit inside a ternary / match / parentheses.
        val stringLiteral = psiElement.context as? StringLiteralExpression ?: return null
        val argument = templateArgumentFromLiteral(stringLiteral) ?: return null
        val assignment = argument.parent as? AssignmentExpression ?: return null
        if (assignment.value != argument) {
            return null
        }
        val fieldRef = assignment.variable as? FieldReference ?: return null

        // Check it's $this->view
        val variable = fieldRef.classReference as? Variable ?: return null
        if (variable.name != "this" || fieldRef.name != "view") {
            return null
        }

        val containingFile = psiElement.containingFile
        val virtualFile = containingFile.virtualFile
        val controllerPath = controllerPathFromControllerFile(virtualFile)
            ?: return null


        val topSourceDirectory = topSourceDirectoryFromSourceFile(
            settings,
            containingFile
        ) ?: return null
        val allTemplatesPaths = allTemplatePathsFromTopSourceDirectory(
            psiElement.project,
            settings,
            topSourceDirectory
        ) ?: return null

        return templateNamesOfClickedLiteral(stringLiteral, argument).flatMap { name ->
            val resolution = resolveTemplateViewPaths(
                templateLookups(name, emptyList(), settings).single(),
                settings,
                controllerPath,
                allTemplatesPaths
            )
            resolution?.toFiles(psiElement.project, allTemplatesPaths).orEmpty()
        }.distinct().toTypedArray()
    }

    private fun handleViewBuilderCall(psiElement: PsiElement, settings: Settings): Array<PsiElement>? {
        // Patterns:
        // 1. $this->viewBuilder()->setTemplate('template_name')
        // 2. $this->viewBuilder()->setTemplatePath('path')->setTemplate('name')  (chained)
        // We want to match when clicking on the string literal.
        // The literal may sit inside a ternary / match / parentheses.
        val stringLiteral = psiElement.context as? StringLiteralExpression ?: return null
        val argument = templateArgumentFromLiteral(stringLiteral) ?: return null
        val parameterList = argument.parent as? ParameterList ?: return null
        val methodRef = parameterList.parent as? MethodReference ?: return null

        // Check if this is a setTemplate or setTemplatePath call
        val methodName = methodRef.name
        if (methodName != "setTemplate" && methodName != "setTemplatePath") {
            return null
        }

        val receiverMethodRef = methodRef.classReference as? MethodReference ?: return null
        val receiverMethodName = receiverMethodRef.name

        // Handle setTemplatePath in a chain (user clicked on the path)
        if (methodName == "setTemplatePath" && receiverMethodName == "viewBuilder") {
            val receiverVariable = receiverMethodRef.classReference as? Variable ?: return null
            if (receiverVariable.name != "this") return null

            // Check if this setTemplatePath is chained with a setTemplate
            val containingMethod = PsiTreeUtil.getParentOfType(
                methodRef,
                com.jetbrains.php.lang.psi.elements.Method::class.java
            )
            val chainedSetTemplate = findChainedSetTemplate(methodRef, containingMethod)

            if (chainedSetTemplate != null) {
                // This is chained - navigate to the final view(s). The template may be a ternary / match.
                val templateValues = templateNamesFromExpression(chainedSetTemplate.parameterList?.parameters?.getOrNull(0))
                if (templateValues.isEmpty()) return null
                val lookups = templateNamesOfClickedLiteral(stringLiteral, argument).flatMap { viewContents ->
                    templateValues.map {
                        PluginLookupResult.NoPlugin("/" + joinViewPath(viewContents, renderedTemplateName(it, settings)))
                    }
                }

                return navigateToViews(psiElement, settings, lookups)
            }

            // Standalone setTemplatePath - not supported for goto-declaration
            return null
        }

        if (methodName != "setTemplate" || !isCalledOnViewBuilder(methodRef)) {
            return null
        }

        val paths = templatePathsOfContainingMethod(methodRef)
        val lookups = templateNamesOfClickedLiteral(stringLiteral, argument).flatMap { templateLookups(it, paths, settings) }

        return navigateToViews(psiElement, settings, lookups)
    }

    /**
     * Find a setTemplate call that is chained with the given setTemplatePath call.
     *
     * Looks for: $this->viewBuilder()->setTemplatePath('path')->setTemplate('name')
     * where methodRef is the setTemplatePath call.
     */
    private fun findChainedSetTemplate(
        setTemplatePathRef: MethodReference,
        containingMethod: com.jetbrains.php.lang.psi.elements.Method?
    ): MethodReference? {
        if (containingMethod == null) return null

        val allMethodRefs = PsiTreeUtil.findChildrenOfType(containingMethod, MethodReference::class.java)

        return allMethodRefs.find { methodRef ->
            if (methodRef.name != "setTemplate") return@find false

            // Check if its receiver is our setTemplatePath
            val receiver = methodRef.classReference as? MethodReference ?: return@find false
            receiver == setTemplatePathRef
        }
    }

    /**
     * Helper to navigate to the view files with the given view names.
     */
    private fun navigateToViews(
        psiElement: PsiElement,
        settings: Settings,
        lookups: List<PluginLookupResult>
    ): Array<PsiElement>? {
        val containingFile = psiElement.containingFile
        val virtualFile = containingFile.virtualFile
        val controllerPath = controllerPathFromControllerFile(virtualFile)
            ?: return null

        val topSourceDirectory = topSourceDirectoryFromSourceFile(
            settings,
            containingFile
        ) ?: return null
        val allTemplatesPaths = allTemplatePathsFromTopSourceDirectory(
            psiElement.project,
            settings,
            topSourceDirectory
        ) ?: return null

        return lookups.flatMap { lookup ->
            val resolution = resolveTemplateViewPaths(
                lookup,
                settings,
                controllerPath,
                allTemplatesPaths
            )
            resolution?.toFiles(psiElement.project, allTemplatesPaths).orEmpty()
        }.distinct().toTypedArray()
    }

    override fun getActionText(dataContext: DataContext): String? = null
}
