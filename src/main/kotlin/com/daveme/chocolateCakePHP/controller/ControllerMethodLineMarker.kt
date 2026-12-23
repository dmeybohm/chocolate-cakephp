package com.daveme.chocolateCakePHP.controller

import com.daveme.chocolateCakePHP.*
import com.daveme.chocolateCakePHP.cake.*
import com.daveme.chocolateCakePHP.view.template.MethodTemplateNames
import com.daveme.chocolateCakePHP.view.template.actionNamesFromControllerMethod
import com.daveme.chocolateCakePHP.view.template.actionNamesFromRenderCall
import com.daveme.chocolateCakePHP.view.template.actionNamesFromViewAssignment
import com.daveme.chocolateCakePHP.view.template.actionNamesFromViewBuilderCall
import com.daveme.chocolateCakePHP.view.navigation.viewFileGutterMarker
import com.daveme.chocolateCakePHP.view.template.ClassTemplateLookup
import com.daveme.chocolateCakePHP.view.template.actionViewFiles
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerInfo
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerProvider
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.AssignmentExpression
import com.jetbrains.php.lang.psi.elements.FieldReference
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.Variable

class ControllerMethodLineMarker : RelatedItemLineMarkerProvider() {

    //
    // Add a Cake icon with a list of all the view files next to the action name.
    //
    private fun markerForAllViewFilesInAction(
        project: Project,
        relatedLookupInfo: RelatedLookupInfo,
        element: PsiElement
    ): RelatedItemLineMarkerInfo<*>? {
        if (element.firstChild != null) {
            return null
        }
        val method = element.parent
        if (method !is Method) {
            return null
        }
        if (method.nameIdentifier != element) {
            return null
        }
        if (!method.access.isPublic) {
            return null
        }

        val virtualFile = relatedLookupInfo.file.virtualFile ?: return null
        val kind = actionOwnerKindOf(relatedLookupInfo.settings, virtualFile) ?: return null
        val isAction = isActionMethod(method, kind)
        val actionNames = actionNamesFromControllerMethod(method, isAction)
            ?: return null
        // A method that is not an action has only the templates it names, so its default is a template name:
        return relatedItemLineMarkerInfo(
            project,
            actionNames,
            relatedLookupInfo,
            element,
            useAltLabel = !isAction,
        )
    }

    //
    // Add a marker for a single $this->render() call near on the render identifier.
    //
    private fun markerForSingleRenderCallInAction(
        project: Project,
        relatedLookupInfo: RelatedLookupInfo,
        element: PsiElement,
    ): RelatedItemLineMarkerInfo<*>? {
        if (element.firstChild != null) {
            return null
        }
        val variable = element.parent as? Variable ?: return null
        if (variable.name != "this") {
            return null
        }
        val methodReference = variable.parent as? MethodReference ?: return null
        val actionNames = actionNamesFromRenderCall(methodReference)
            ?: return null

        return relatedItemLineMarkerInfo(
            project,
            actionNames,
            relatedLookupInfo,
            element,
            useAltLabel = true,
        )
    }

    //
    // Add a marker for a single $this->viewBuilder()->setTemplate() call near the setTemplate identifier.
    //
    private fun markerForSingleViewBuilderCallInAction(
        project: Project,
        relatedLookupInfo: RelatedLookupInfo,
        element: PsiElement,
    ): RelatedItemLineMarkerInfo<*>? {
        if (element.firstChild != null) {
            return null
        }

        // Check if this element is the "this" variable (following the same pattern as render())
        val variable = element.parent as? Variable ?: return null
        if (variable.name != "this") {
            return null
        }

        // Get the viewBuilder() method reference
        // The variable's parent should be a MethodReference
        val viewBuilderMethodRef = variable.parent as? MethodReference ?: return null
        if (viewBuilderMethodRef.name != "viewBuilder") {
            return null
        }

        // Check if there's a setTemplate call in the chain
        // For simple calls: $this->viewBuilder()->setTemplate()
        // For chained calls: $this->viewBuilder()->setTemplatePath()->setTemplate()
        val setTemplateRef = findSetTemplateInChain(viewBuilderMethodRef) ?: return null

        // The names of this specific setTemplate call
        val actionNames = actionNamesFromViewBuilderCall(setTemplateRef)
            ?: return null

        return relatedItemLineMarkerInfo(
            project,
            actionNames,
            relatedLookupInfo,
            element,
            useAltLabel = true,
        )
    }

    /**
     * Find the last setTemplate() call in a method chain starting from viewBuilder(), the one
     * whose template is rendered. Returns null if no setTemplate is found in the chain.
     */
    private fun findSetTemplateInChain(viewBuilderRef: MethodReference): MethodReference? {
        // Find methods that have viewBuilder or a method in its chain as their classReference
        var currentRef : MethodReference? = viewBuilderRef
        var last: MethodReference? = null

        while (currentRef is MethodReference) {
            if (currentRef.name == "setTemplate") {
                last = currentRef
            }
            currentRef = currentRef.parent as? MethodReference
        }
        return last
    }

    //
    // Add a marker for a single $this->view = 'template' assignment.
    //
    private fun markerForViewAssignment(
        project: Project,
        relatedLookupInfo: RelatedLookupInfo,
        element: PsiElement,
    ): RelatedItemLineMarkerInfo<*>? {
        if (element.firstChild != null) {
            return null
        }

        // Check if this element is the "this" variable
        val variable = element.parent as? Variable ?: return null
        if (variable.name != "this") {
            return null
        }

        // Check if variable.parent is a FieldReference for "view"
        val fieldRef = variable.parent as? FieldReference ?: return null
        if (fieldRef.name != "view") {
            return null
        }

        // Check if this FieldReference is part of an assignment
        val assignment = fieldRef.parent as? AssignmentExpression ?: return null
        if (assignment.variable != fieldRef) {
            return null
        }

        // The names of this assignment
        val actionNames = actionNamesFromViewAssignment(assignment)
            ?: return null

        return relatedItemLineMarkerInfo(
            project,
            actionNames,
            relatedLookupInfo,
            element,
            useAltLabel = true,
        )
    }

    /**
     * Find the outermost MethodReference in a chain.
     * For: $this->viewBuilder()->setTemplate('x'), returns setTemplate reference
     * For: $this->viewBuilder()->setTemplatePath('y')->setTemplate('x'), returns setTemplate reference
     *
     * Method chaining in PSI works via classReference, not parent-child:
     * - setTemplate.classReference = setTemplatePath
     * - setTemplatePath.classReference = viewBuilder
     */
    private fun findOutermostMethodReference(startRef: MethodReference): MethodReference? {
        var current = startRef

        // Find which MethodReferences in the same scope have this as their classReference
        val containingMethod = PsiTreeUtil.getParentOfType(startRef, Method::class.java) ?: return startRef
        val allMethodRefs = PsiTreeUtil.findChildrenOfType(containingMethod, MethodReference::class.java)

        // Keep finding method references that have the current one as their classReference
        while (true) {
            val nextRef = allMethodRefs.find { it.classReference == current }
            if (nextRef != null) {
                current = nextRef
            } else {
                break
            }
        }

        return current
    }

    private fun relatedItemLineMarkerInfo(
        project: Project,
        names: MethodTemplateNames,
        relatedLookupInfo: RelatedLookupInfo,
        element: PsiElement,
        useAltLabel: Boolean = false,
    ): RelatedItemLineMarkerInfo<PsiElement>? {
        val settings = relatedLookupInfo.settings
        val lookup = ClassTemplateLookup.of(project, settings, relatedLookupInfo.file) ?: return null
        val viewFiles = lookup.actionViewFiles(settings, names) ?: return null
        return viewFileGutterMarker(element, viewFiles.files, viewFiles.allViewPaths, useAltLabel)
    }

    private fun addLineMarkerUnique(
        collection: MutableCollection<in RelatedItemLineMarkerInfo<*>>,
        newMarker: RelatedItemLineMarkerInfo<*>?,
    ) {
        if (newMarker == null) {
            return
        }
        for (lineMarkerInfo in collection) {
            val markerElement = lineMarkerInfo as? RelatedItemLineMarkerInfo<*> ?: continue
            val element = markerElement.element ?: return
            val otherElement = newMarker.element
            if (element == otherElement) {
                return
            }
        }
        collection.add(newMarker)
    }

    override fun collectNavigationMarkers(
        element: PsiElement,
        result: MutableCollection<in RelatedItemLineMarkerInfo<*>>
    ) {
        val project = element.project
        if (DumbService.getInstance(project).isDumb) {
            return
        }

        val settings = Settings.getInstance(project)
        if (!settings.enabled) {
            return
        }

        val file = element.containingFile ?: return
        val virtualFile = file.virtualFile ?: return

        val ownerPath = viewOwnerPathFromFile(project, settings, virtualFile) ?: return
        val relatedLookupInfo = RelatedLookupInfo(
            project = project,
            file = file,
            settings = settings,
            ownerPath = ownerPath
        )

        val allViewFilesMarker = markerForAllViewFilesInAction(project, relatedLookupInfo, element)
        addLineMarkerUnique(result, allViewFilesMarker)

        val renderViewMarker = markerForSingleRenderCallInAction(project, relatedLookupInfo, element)
        addLineMarkerUnique(result, renderViewMarker)

        // Add line markers for ViewBuilder setTemplate calls
        val viewBuilderMarker = markerForSingleViewBuilderCallInAction(project, relatedLookupInfo, element)
        addLineMarkerUnique(result, viewBuilderMarker)

        // Add line markers for $this->view assignments (CakePHP 2)
        val viewAssignmentMarker = markerForViewAssignment(project, relatedLookupInfo, element)
        addLineMarkerUnique(result, viewAssignmentMarker)
    }
}
