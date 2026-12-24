package com.daveme.chocolateCakePHP.controller

import com.daveme.chocolateCakePHP.cake.actionOwnerKindOf
import com.daveme.chocolateCakePHP.cake.actionOwnerPathFromFile
import com.daveme.chocolateCakePHP.cake.isActionMethod
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.view.navigation.viewFileGutterMarker
import com.daveme.chocolateCakePHP.view.template.ClassTemplateLookup
import com.daveme.chocolateCakePHP.view.template.MethodTemplateNames
import com.daveme.chocolateCakePHP.view.template.actionNamesFromCall
import com.daveme.chocolateCakePHP.view.template.actionNamesFromControllerMethod
import com.daveme.chocolateCakePHP.view.template.actionViewFiles
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerInfo
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerProvider
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.jetbrains.php.lang.psi.elements.AssignmentExpression
import com.jetbrains.php.lang.psi.elements.FieldReference
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.Variable

class ControllerMethodLineMarker : RelatedItemLineMarkerProvider() {

    /**
     * A marker on the name of an action with all of its view files.
     */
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

    /**
     * A marker on the `$this` of a `$this->render()` call.
     */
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
        val actionNames = actionNamesFromCall(methodReference)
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
     * A marker on the `$this` of a `$this->viewBuilder()->setTemplate()` call.
     */
    private fun markerForSingleViewBuilderCallInAction(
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

        val viewBuilderMethodRef = variable.parent as? MethodReference ?: return null
        if (viewBuilderMethodRef.name != "viewBuilder") {
            return null
        }

        // For simple calls: $this->viewBuilder()->setTemplate()
        // For chained calls: $this->viewBuilder()->setTemplatePath()->setTemplate()
        val setTemplateRef = findSetTemplateInChain(viewBuilderMethodRef) ?: return null

        val actionNames = actionNamesFromCall(setTemplateRef)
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

    /**
     * A marker on the `$this` of a `$this->view = 'template'` assignment.
     */
    private fun markerForViewAssignment(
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

        val fieldRef = variable.parent as? FieldReference ?: return null
        if (fieldRef.name != "view") {
            return null
        }

        val assignment = fieldRef.parent as? AssignmentExpression ?: return null
        if (assignment.variable != fieldRef) {
            return null
        }

        val actionNames = actionNamesFromCall(assignment)
            ?: return null

        return relatedItemLineMarkerInfo(
            project,
            actionNames,
            relatedLookupInfo,
            element,
            useAltLabel = true,
        )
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
        return viewFileGutterMarker(element, viewFiles.files, viewFiles.locations, useAltLabel)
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

        val ownerPath = actionOwnerPathFromFile(project, settings, virtualFile) ?: return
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

        val viewBuilderMarker = markerForSingleViewBuilderCallInAction(project, relatedLookupInfo, element)
        addLineMarkerUnique(result, viewBuilderMarker)

        val viewAssignmentMarker = markerForViewAssignment(project, relatedLookupInfo, element)
        addLineMarkerUnique(result, viewAssignmentMarker)
    }
}
