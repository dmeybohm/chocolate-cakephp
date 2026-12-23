package com.daveme.chocolateCakePHP.navigation

import com.daveme.chocolateCakePHP.cake.AllViewPaths
import com.daveme.chocolateCakePHP.cake.CakeIcons
import com.daveme.chocolateCakePHP.controller.CreateViewFileAction
import com.daveme.chocolateCakePHP.controller.ViewFileCreatedHandler
import com.intellij.codeInsight.navigation.PsiTargetNavigator
import com.intellij.codeInsight.navigation.impl.PsiTargetPresentationRenderer
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.ui.awt.RelativePoint
import com.intellij.util.PsiNavigateUtil
import com.jetbrains.php.PhpIcons
import com.jetbrains.php.PhpPresentationUtil
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.MethodReference
import java.awt.Point
import java.awt.event.MouseEvent
import javax.swing.Icon
import javax.swing.SwingUtilities


fun showErrorDialog(error: String, dialogTitle: String) {
    ApplicationManager.getApplication().invokeLater {
        Messages.showErrorDialog(error, dialogTitle)
    }
}

fun MouseEvent.getScreenPoint(): Point? {
    // Convert the point relative to the component to a screen point
    val point = this.point
    val component = this.component
    return if (component != null) {
        SwingUtilities.convertPointToScreen(point, component)
        point
    } else {
        null
    }
}

fun showPsiFilePopup(
    files: List<PsiFile>,
    project: Project,
    point: RelativePoint
) {
    val elements = files
        .sortedBy { it.virtualFile.path }
        .toTypedArray<PsiElement>()
    PsiTargetNavigator(elements)
        .presentationProvider(CakePhpNavigationPresentationProvider())
        .createPopup(project, title="Select Target to Navigate")
        .show(point)
}

fun showPsiFilePopupFromEditor(
    files: List<PsiFile>,
    project: Project,
    editor: Editor
) {
    val elements = files
        .sortedBy { it.virtualFile.path }
        .toTypedArray<PsiElement>()
    PsiTargetNavigator(elements)
        .presentationProvider(CakePhpNavigationPresentationProvider())
        .createPopup(project, title="Select Target to Navigate")
        .showInBestPositionFor(editor)
}

fun showPsiElementPopupFromEditor(
    places: List<PsiElement>,
    project: Project,
    editor: Editor,
    relativePoint: RelativePoint?
) {
    val popup = PsiTargetNavigator(places.toTypedArray())
        .presentationProvider(CakePhpNavigationPresentationProvider())
        .createPopup(project, title="Select Target to Navigate")
    if (relativePoint != null) {
        popup.show(relativePoint)
    } else {
        popup.showInBestPositionFor(editor)
    }
}

/**
 * Navigates to the one target, offers a popup to choose among several, or reports that there
 * are none.
 */
fun openNavigationTargets(
    project: Project,
    targetList: List<PsiElement>,
    editor: Editor?,
    relativePoint: RelativePoint?
) {
    when (targetList.size) {
        0 -> {
            showErrorDialog("No related file found", "Chocolate CakePHP")
        }
        1 -> {
            PsiNavigateUtil.navigate(targetList.first())
        }
        else -> {
            if (editor != null) {
                showPsiElementPopupFromEditor(targetList, project, editor, relativePoint)
            } else {
                val popup = PsiTargetNavigator(targetList.toTypedArray())
                    .presentationProvider(CakePhpNavigationPresentationProvider())
                    .createPopup(project, title="Select Target to Navigate")
                if (relativePoint != null) {
                    popup.show(relativePoint)
                } else {
                    popup.showCenteredInCurrentWindow(project)
                }
            }
        }
    }
}

fun createViewActionPopupFromAllViewPaths(
    allViewPaths: AllViewPaths,
    useAltLabel: Boolean = false,
    onCreated: ViewFileCreatedHandler? = null,
): DefaultActionGroup {
    val defaultActionGroup = DefaultActionGroup()
    val defaultOptionTitle = if (useAltLabel)
        "Create ${allViewPaths.defaultViewPath.altLabel}"
    else
        "Create ${allViewPaths.defaultViewPath.label}"
    defaultActionGroup.add(
        CreateViewFileAction(
            title = defaultOptionTitle,
            destinationPath = allViewPaths.defaultViewPath.fullPath,
            allowEdit = false,
            onCreated = onCreated,
        )
    )
    allViewPaths.otherViewPaths.distinctBy { it.label }.map { otherViewPath ->
        defaultActionGroup.add(
            CreateViewFileAction(
                title = "Create ${otherViewPath.label}",
                destinationPath = otherViewPath.fullPath,
                allowEdit = false,
                onCreated = onCreated,
            )
        )
    }
    defaultActionGroup.addSeparator()
    defaultActionGroup.add(
        CreateViewFileAction(
            title = "Create Custom View File",
            destinationPath = allViewPaths.defaultViewPath.fullPath,
            allowEdit = true,
            onCreated = onCreated,
        )
    )
    // A label that can be created in several places has an action for each, spelled out in full:
    val dataViewPaths = allViewPaths.dataViewPaths.distinctBy { it.fullPath }
    val repeatedLabels = dataViewPaths.groupBy { it.label }.filterValues { it.size > 1 }.keys
    dataViewPaths.map { dataViewPath ->
        val title = if (dataViewPath.label in repeatedLabels)
            "Create ${dataViewPath.label} View File ${dataViewPath.fullPath}"
        else
            "Create ${dataViewPath.label} View File"
        defaultActionGroup.add(
            CreateViewFileAction(
                title = title,
                destinationPath = dataViewPath.fullPath,
                allowEdit = false,
                onCreated = onCreated,
            )
        )
    }
    return defaultActionGroup
}

class CakePhpNavigationPresentationProvider : PsiTargetPresentationRenderer<PsiElement>() {
    override fun getContainerText(element: PsiElement): String? {
        val file = element.containingFile
        if (file != null) {
            val virtualFile = file.virtualFile
            if (virtualFile != null)
                return PhpPresentationUtil.getPresentablePathForFile(
                    virtualFile,
                    element.project
                ) //virtualFile.presentableName
        }
        return super.getContainerText(element)
    }

    override fun getElementText(element: PsiElement): String {
        val file = element.containingFile
        if (file != null) {
            val virtualFile = file.virtualFile
            if (virtualFile != null) {
                val path = virtualFile.path
                if (path.contains("/Controller/")) {
                    // Get containing method if call is inside a controller:
                    val method = PsiTreeUtil.getParentOfType(element, Method::class.java)
                    if (method != null) {
                        return super.getElementText(method)
                    }
                } else if (element is MethodReference) {
                    return virtualFile.name
                }
            }
        }
        return super.getElementText(element)
    }

    override fun getIcon(element: PsiElement): Icon {
        val path = element.containingFile.virtualFile?.path
        return if (path == null) {
            PhpIcons.FUNCTION
        } else if (path.contains("/Controller/")) {
            CakeIcons.LOGO_SVG
        } else {
            PhpIcons.PHP_FILE
        }
    }
}