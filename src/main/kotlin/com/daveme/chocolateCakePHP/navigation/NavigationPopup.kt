package com.daveme.chocolateCakePHP.navigation

import com.daveme.chocolateCakePHP.CakeIcons
import com.intellij.codeInsight.navigation.PsiTargetNavigator
import com.intellij.codeInsight.navigation.impl.PsiTargetPresentationRenderer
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

/**
 * Shows an error later on the UI thread, so that any thread can report one.
 */
fun showErrorDialog(error: String, dialogTitle: String) {
    ApplicationManager.getApplication().invokeLater {
        Messages.showErrorDialog(error, dialogTitle)
    }
}

/**
 * Where on the screen the event happened, or null when it has no component.
 */
fun MouseEvent.getScreenPoint(): Point? {
    val point = this.point
    val component = this.component
    return if (component != null) {
        SwingUtilities.convertPointToScreen(point, component)
        point
    } else {
        null
    }
}

/**
 * Offers [files] in a popup at [point], ordered by path.
 */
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

/**
 * Offers [files] in a popup placed for [editor], ordered by path.
 */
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

/**
 * Offers [places] in a popup at [relativePoint], or placed for [editor] when it is null.
 */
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

/**
 * How a target is shown in a navigation popup: a place in a controller by the method it is in, and
 * any other call by its file.
 */
class CakePhpNavigationPresentationProvider : PsiTargetPresentationRenderer<PsiElement>() {
    override fun getContainerText(element: PsiElement): String? {
        val file = element.containingFile
        if (file != null) {
            val virtualFile = file.virtualFile
            if (virtualFile != null)
                return PhpPresentationUtil.getPresentablePathForFile(
                    virtualFile,
                    element.project
                )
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
