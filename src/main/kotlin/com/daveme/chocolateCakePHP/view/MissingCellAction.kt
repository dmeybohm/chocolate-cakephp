package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.ActionOwnerKind
import com.daveme.chocolateCakePHP.cake.CellName
import com.daveme.chocolateCakePHP.cake.cellClassFqn
import com.daveme.chocolateCakePHP.cake.isActionName
import com.daveme.chocolateCakePHP.controller.ViewFileCreatedHandler
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.pom.Navigatable
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.SmartPointerManager
import com.intellij.psi.codeStyle.CodeStyleManager
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.PhpPsiElementFactory
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.PhpClass

/**
 * An action a `cell()` call names that its cell class exists without, and that can be added to
 * the class as a method.
 */
data class MissingCellAction(
    val cellClass: PhpClass,
    val action: String,
    val parameters: List<String>,
    val returnsVoid: Boolean,
) {
    companion object {

        /**
         * The action [call] names for [cellName], or null when the class is missing or not one
         * file of the project, already has a method of that name, or the action cannot be
         * written as a method.
         */
        fun of(call: MethodReference, cellName: CellName): MissingCellAction? {
            val project = call.project
            if (DumbService.getInstance(project).isDumb) {
                return null
            }
            val settings = Settings.getInstance(project)
            if (!settings.cake3Enabled) {
                return null
            }
            val action = cellName.actionOrDefault
            if (!isPhpIdentifier(action) || !isActionName(action, ActionOwnerKind.Cell)) {
                return null
            }
            val cellClass = PhpIndex.getInstance(project)
                .getClassesByFQN(cellClassFqn(settings, cellName))
                .singleOrNull()
                ?: return null
            if (cellClass.methods.any { it.name.equals(action, ignoreCase = true) }) {
                return null
            }
            val file = cellClass.containingFile?.virtualFile ?: return null
            if (!file.isWritable || !ProjectFileIndex.getInstance(project).isInContent(file)) {
                return null
            }
            return MissingCellAction(
                cellClass = cellClass,
                action = action,
                parameters = actionParameters(call.parameters.getOrNull(1)),
                returnsVoid = settings.cakeMajorVersion >= 4,
            )
        }
    }
}

/**
 * Adds [missingAction]'s method at the end of its class, and returns where to open it: just
 * inside the method's braces. Must be called in a write action.
 */
fun addMissingCellAction(project: Project, missingAction: MissingCellAction): Navigatable? {
    val cellClass = missingAction.cellClass
    val closingBrace = cellClass.lastChild?.takeIf { it.text == "}" } ?: return null
    val returnType = if (missingAction.returnsVoid) ": void" else ""
    val method = PhpPsiElementFactory.createMethod(
        project,
        "public function ${missingAction.action}(${missingAction.parameters.joinToString(", ")})$returnType\n{\n}"
    )
    val added = cellClass.addBefore(method, closingBrace)
    val codeStyleManager = CodeStyleManager.getInstance(project)
    val formatted = codeStyleManager.reformat(added) as? Method ?: return null
    val file = cellClass.containingFile
    val document = PsiDocumentManager.getInstance(project).getDocument(file) ?: return null
    PsiDocumentManager.getInstance(project).doPostponedOperationsAndUnblockDocument(document)
    return OpenFileDescriptor(project, file.virtualFile, methodBodyOffset(formatted))
}

/**
 * Adds the action a cell's template was created for to the cell class, when the class lacks
 * it, and opens the new method in place of the template.
 */
class CreateMissingCellActionHandler(
    call: MethodReference,
    private val cellNames: Map<String, CellName>,
) : ViewFileCreatedHandler {

    private val callPointer = SmartPointerManager.createPointer(call)

    override fun viewFileCreated(project: Project, destinationPath: String): Navigatable? {
        val call = callPointer.element ?: return null
        val cellName = cellNames[destinationPath] ?: return null
        val missingAction = MissingCellAction.of(call, cellName) ?: return null
        return addMissingCellAction(project, missingAction)
    }
}
