package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.ActionOwnerKind
import com.daveme.chocolateCakePHP.cake.CELL_PARENT_CLASS
import com.daveme.chocolateCakePHP.cake.CellName
import com.daveme.chocolateCakePHP.cake.cellClassFqn
import com.daveme.chocolateCakePHP.cake.isActionName
import com.daveme.chocolateCakePHP.cake.parseCellName
import com.daveme.chocolateCakePHP.controller.ViewFileCreatedHandler
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.pom.Navigatable
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.SmartPointerManager
import com.intellij.psi.codeStyle.CodeStyleManager
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.ProcessingContext
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.PhpPsiElementFactory
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.jetbrains.php.lang.psi.elements.PhpPsiElement
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

/**
 * An action a `cell()` call names that its cell class exists without.
 */
data class MissingCellAction(
    val cellClass: PhpClass,
    val action: String,
    val parameters: List<String>,
    val returnsVoid: Boolean,
) {
    /**
     * Whether the action can be added to the class: it is an identifier and not one of the
     * framework's cell methods, and the class's file is a writable file of the project.
     */
    val canCreate: Boolean
        get() {
            if (!isPhpIdentifier(action) || !isActionName(action, ActionOwnerKind.Cell)) {
                return false
            }
            val file = cellClass.containingFile?.virtualFile ?: return false
            return file.isWritable && ProjectFileIndex.getInstance(cellClass.project).isInContent(file)
        }

    /**
     * The action as the class and method, such as `InventoryCell::summary()`.
     */
    val label: String get() = "${cellClass.name}::$action()"

    companion object {

        /**
         * The action [call] names for [cellName], or null when the cell class is missing or
         * ambiguous, has a method of that name, or may inherit one from a parent the plugin
         * cannot resolve.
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
            val file = call.containingFile?.originalFile?.virtualFile ?: return null
            val templatesDir = cellCallTemplatesDir(project, settings, file) ?: return null
            val cellClass = PhpIndex.getInstance(project)
                .getClassesByFQN(cellClassFqn(settings, cellName))
                .singleOrNull()
                ?: return null
            val action = cellName.actionOrDefault
            if (cellClass.methods.any { it.name.equals(action, ignoreCase = true) }) {
                return null
            }
            if (!extendsCell(cellClass)) {
                return null
            }
            return MissingCellAction(
                cellClass = cellClass,
                action = action,
                parameters = actionParameters(call.parameters.getOrNull(1)),
                returnsVoid = cellStrictTypes(templatesDir),
            )
        }

        /**
         * The action a `cell()` call names with a literal cell name, as [of] gives it.
         */
        fun of(call: MethodReference): MissingCellAction? {
            if (!CellMethodPattern.accepts(call, ProcessingContext())) {
                return null
            }
            val literal = call.parameters.firstOrNull() as? StringLiteralExpression ?: return null
            if (PsiTreeUtil.getChildOfType(literal, PhpPsiElement::class.java) != null) {
                return null
            }
            if (!namesItsAction(literal.contents)) {
                return null
            }
            val cellName = parseCellName(literal.contents) ?: return null
            return of(call, cellName)
        }

        private fun extendsCell(cellClass: PhpClass): Boolean {
            val seen = mutableSetOf<String>()
            var current: PhpClass? = cellClass
            while (current != null && seen.add(current.fqn)) {
                if (current.fqn.equals(CELL_PARENT_CLASS, ignoreCase = true)) {
                    return true
                }
                current = current.superClass
            }
            return false
        }
    }
}

/**
 * Whether the action CakePHP invokes for the cell name [cell] is the one `parseCellName` reads.
 * CakePHP takes an action only from exactly one `::`, so it invokes an empty action for a name
 * ending in `::`, and `display` for a name with a second `::`.
 */
fun namesItsAction(cell: String): Boolean {
    val parts = cell.split("::")
    return parts.size <= 2 && parts.getOrNull(1)?.isEmpty() != true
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
    val file = cellClass.containingFile
    val documentManager = PsiDocumentManager.getInstance(project)
    val document = documentManager.getDocument(file) ?: return null
    val pointer = SmartPointerManager.createPointer(cellClass.addBefore(method, closingBrace))
    documentManager.doPostponedOperationsAndUnblockDocument(document)
    documentManager.commitDocument(document)
    val added = pointer.element ?: return null
    // From the whitespace before the method, to separate it from the member above:
    val start = added.prevSibling?.textRange?.startOffset ?: added.textRange.startOffset
    CodeStyleManager.getInstance(project).reformatRange(file, start, added.textRange.endOffset)
    documentManager.doPostponedOperationsAndUnblockDocument(document)
    val formatted = pointer.element as? Method ?: return null
    return OpenFileDescriptor(project, file.virtualFile, methodBodyOffset(formatted))
}

/**
 * Adds the action [call] names for [cellName] to its cell class, when it is missing and can be
 * added, and opens the new method.
 */
fun createMissingCellAction(project: Project, call: MethodReference, cellName: CellName?) {
    WriteCommandAction.runWriteCommandAction(project, "Create Cell Action", null, Runnable {
        val missingAction = (if (cellName != null) MissingCellAction.of(call, cellName) else MissingCellAction.of(call))
            ?.takeIf { it.canCreate }
            ?: return@Runnable
        addMissingCellAction(project, missingAction)?.navigate(true)
    })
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
        val missingAction = MissingCellAction.of(call, cellName)?.takeIf { it.canCreate } ?: return null
        return addMissingCellAction(project, missingAction)
    }
}
