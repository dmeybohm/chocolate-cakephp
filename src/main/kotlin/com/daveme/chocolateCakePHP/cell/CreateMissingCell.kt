package com.daveme.chocolateCakePHP.cell

import com.daveme.chocolateCakePHP.view.createProjectFile
import com.daveme.chocolateCakePHP.view.createViewFile
import com.intellij.ide.fileTemplates.FileTemplateManager
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.PhpClass
import org.jetbrains.annotations.TestOnly

/**
 * The choices tests make in place of the create cell dialog, or null for the defaults.
 */
@TestOnly
@Volatile
var createCellChoicesInTests: ((MissingCell) -> CreateCellChoices)? = null

/**
 * Asks where to create [missingCell]'s files, creates them in one command, and opens the
 * class at its action.
 */
fun createMissingCell(project: Project, missingCell: MissingCell) {
    if (!missingCell.canCreate) {
        return
    }
    val choices = if (ApplicationManager.getApplication().isUnitTestMode) {
        createCellChoicesInTests?.invoke(missingCell) ?: CreateCellChoices.defaultsOf(missingCell)
    } else {
        val dialog = CreateCellDialog(project, missingCell)
        if (!dialog.showAndGet()) {
            return
        }
        dialog.choices
    }
    WriteCommandAction.runWriteCommandAction(project, "Create Cell", null, Runnable {
        val classFile = createProjectFile(
            project,
            choices.classPath,
            cellClassText(project, missingCell),
            "Create Cell",
        ) ?: return@Runnable
        choices.templates.forEachIndexed { index, template ->
            if (template.create && missingCell.templates.getOrNull(index)?.exists == false) {
                createViewFile(project, template.path)
            }
        }
        OpenFileDescriptor(project, classFile.virtualFile, actionBodyOffset(classFile, missingCell.action))
            .navigate(true)
    })
}

private fun cellClassText(project: Project, missingCell: MissingCell): String {
    val manager = FileTemplateManager.getInstance(project)
    val properties = manager.defaultProperties
    properties.setProperty("STRICT_TYPES", missingCell.strictTypes.toString())
    properties.setProperty("CELL_NAMESPACE", missingCell.classNamespace)
    properties.setProperty("CELL_CLASS", missingCell.className)
    properties.setProperty("CELL_ACTION", missingCell.action)
    properties.setProperty("CELL_PARAMETERS", missingCell.actionParameters.joinToString(", "))
    properties.setProperty("RETURN_TYPE", if (missingCell.strictTypes) ": void" else "")
    return manager.getInternalTemplate("CakePHP Cell.php").getText(properties)
}

// Just inside the action's braces:
private fun actionBodyOffset(classFile: PsiFile, action: String): Int {
    val method = PsiTreeUtil.findChildrenOfType(classFile, PhpClass::class.java)
        .firstNotNullOfOrNull { it.findOwnMethodByName(action) }
        ?: return 0
    return methodBodyOffset(method)
}

/**
 * The offset just inside [method]'s braces, or of the method when it has no body.
 */
fun methodBodyOffset(method: Method): Int {
    val body = method.lastChild
    return if (body.text.startsWith("{")) body.textRange.startOffset + 1 else method.textRange.startOffset
}
