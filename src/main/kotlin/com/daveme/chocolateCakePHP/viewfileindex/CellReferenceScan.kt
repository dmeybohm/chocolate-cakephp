package com.daveme.chocolateCakePHP.viewfileindex

import com.daveme.chocolateCakePHP.cake.extractTemplateNames
import com.daveme.chocolateCakePHP.core.ScopeAssignments
import com.daveme.chocolateCakePHP.core.assignedValueNodes
import com.daveme.chocolateCakePHP.core.firstChildOrNull
import com.daveme.chocolateCakePHP.core.forEachChild
import com.daveme.chocolateCakePHP.core.isFieldReference
import com.daveme.chocolateCakePHP.core.isMethodReference
import com.daveme.chocolateCakePHP.core.isParameterList
import com.daveme.chocolateCakePHP.core.isVariable
import com.daveme.chocolateCakePHP.core.laterUsesOfAssignedVariable
import com.intellij.lang.ASTNode
import com.intellij.psi.TokenType
import com.jetbrains.php.lang.lexer.PhpTokenTypes

/**
 * A `cell()` call, or a `render()` call on the cell it gives.
 */
data class ScannedCellReference(
    /**
     * "cell" or "render".
     */
    val methodName: String,
    /**
     * All literal cell strings, such as "Plugin.Name::action".
     */
    val cellNames: List<String>,
    /**
     * The render() templates, or null for the action's own template.
     */
    val templates: List<String>?,
    /**
     * Offset of the method name, so the reference resolves to this call.
     */
    val offset: Int
)

/**
 * The `cell()` calls and the `render()` calls on cells at or below [node].
 */
internal fun findCellReferences(node: ASTNode, scopeAssignments: ScopeAssignments): List<ScannedCellReference> {
    val result = mutableListOf<ScannedCellReference>()
    findCellReferencesRecursive(node, result, scopeAssignments)
    return result
}

private fun findCellReferencesRecursive(
    node: ASTNode,
    result: MutableList<ScannedCellReference>,
    scopeAssignments: ScopeAssignments
) {
    if (node.isMethodReference()) {
        val cellReference = parseCellReference(node, scopeAssignments)
        if (cellReference != null) {
            result.add(cellReference)
        }
    }
    node.forEachChild { child ->
        findCellReferencesRecursive(child, result, scopeAssignments)
    }
}

private fun parseCellReference(node: ASTNode, scopeAssignments: ScopeAssignments): ScannedCellReference? {
    // Look for:
    //   1. $this->cell('Name') or $this->_View->cell('Name')
    //   2. $this->cell('Name')->render('template')
    //   3. $cell = $this->cell('Name'); $cell->render('template')
    // A render() with no template renders the action's own template, so it is indexed like
    // a bare cell() call. The cell() call itself is left out when an indexed render() stands
    // for it: chained directly, or as the only later use of the variable it is assigned to.
    val methodName = methodNameOf(node) ?: return null
    val offset = methodNameOffsetOf(node) ?: return null
    if (methodName.equals("cell", ignoreCase = true)) {
        if (!isCellCall(node) ||
            isReceiverOfIndexedRender(node, scopeAssignments) ||
            isOnlyRenderedThroughVariable(node, scopeAssignments)
        ) {
            return null
        }
        val cellNames = firstParameterValues(node, scopeAssignments)
        if (cellNames.isEmpty()) {
            return null
        }
        return ScannedCellReference(methodName, cellNames, null, offset)
    }
    if (!methodName.equals("render", ignoreCase = true)) {
        return null
    }
    val receiver = node.firstChildNode ?: return null
    val cellCalls = when {
        receiver.isMethodReference() -> listOf(receiver)
        receiver.isVariable() -> assignedValueNodes(receiver, scopeAssignments)
        else -> emptyList()
    }.filter { it.isMethodReference() && isCellCall(it) }
    val cellNames = cellCalls.flatMap { firstParameterValues(it, scopeAssignments) }.distinct()
    val templates = renderTemplates(node, scopeAssignments)
    if (cellNames.isEmpty() || templates == null) {
        return null
    }
    return ScannedCellReference(methodName, cellNames, templates.ifEmpty { null }, offset)
}

/**
 * The templates a render() call names: empty when it has no template argument, and null
 * when the argument does not resolve to any template name.
 */
private fun renderTemplates(renderNode: ASTNode, scopeAssignments: ScopeAssignments): List<String>? {
    val argument = firstParameterNode(renderNode) ?: return emptyList()
    return extractTemplateNames(argument, scopeAssignments).ifEmpty { null }
}

private fun isCellCall(node: ASTNode): Boolean {
    if (methodNameOf(node)?.equals("cell", ignoreCase = true) != true) {
        return false
    }
    val receiver = node.firstChildNode ?: return false
    return when {
        receiver.isVariable() -> receiver.text == "\$this"
        receiver.isFieldReference() -> {
            val fieldReceiver = receiver.firstChildNode
            fieldReceiver != null && fieldReceiver.isVariable() && fieldReceiver.text == "\$this" &&
                identifierTextOf(receiver) == "_View"
        }
        else -> false
    }
}

private fun isReceiverOfIndexedRender(node: ASTNode, scopeAssignments: ScopeAssignments): Boolean {
    val parent = node.treeParent ?: return false
    return parent.isMethodReference() &&
        parent.firstChildNode == node &&
        methodNameOf(parent)?.equals("render", ignoreCase = true) == true &&
        renderTemplates(parent, scopeAssignments) != null
}

// $cell = $this->cell('Name'), where every later use of $cell is an indexed $cell->render()
private fun isOnlyRenderedThroughVariable(node: ASTNode, scopeAssignments: ScopeAssignments): Boolean {
    val uses = laterUsesOfAssignedVariable(node) ?: return false
    return uses.isNotEmpty() && uses.all { isReceiverOfIndexedRender(it, scopeAssignments) }
}

private fun firstParameterValues(node: ASTNode, scopeAssignments: ScopeAssignments): List<String> {
    val parameter = firstParameterNode(node) ?: return emptyList()
    return extractTemplateNames(parameter, scopeAssignments)
}

private fun firstParameterNode(node: ASTNode): ASTNode? =
    node.firstChildOrNull { it.isParameterList() }?.firstChildOrNull {
        it.elementType != TokenType.WHITE_SPACE && it.elementType != PhpTokenTypes.opCOMMA
    }

private fun identifierTextOf(node: ASTNode): String? =
    node.firstChildOrNull { it.elementType == PhpTokenTypes.IDENTIFIER }?.text
