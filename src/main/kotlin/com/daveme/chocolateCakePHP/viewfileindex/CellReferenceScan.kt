package com.daveme.chocolateCakePHP.viewfileindex

import com.daveme.chocolateCakePHP.cake.extractTemplateNames
import com.daveme.chocolateCakePHP.core.ScopeAssignments
import com.daveme.chocolateCakePHP.core.assignedValueNodes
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
data class CellReferenceInfo(
    val methodName: String,            // "cell" or "render"
    val cellNames: List<String>,       // All literal cell strings, such as "Plugin.Name::action"
    val templates: List<String>?,      // The render() templates, or null for the action's own template
    val offset: Int                    // Offset of the method name, so the reference resolves to this call
)

/**
 * The `cell()` calls and the `render()` calls on cells at or below [node].
 */
internal fun findCellReferences(node: ASTNode, ctx: ScopeAssignments): List<CellReferenceInfo> {
    val result = mutableListOf<CellReferenceInfo>()
    findCellReferencesRecursive(node, result, ctx)
    return result
}

private fun findCellReferencesRecursive(
    node: ASTNode,
    result: MutableList<CellReferenceInfo>,
    ctx: ScopeAssignments
) {
    if (node.isMethodReference()) {
        val cellReference = parseCellReference(node, ctx)
        if (cellReference != null) {
            result.add(cellReference)
        }
    }
    var child = node.firstChildNode
    while (child != null) {
        findCellReferencesRecursive(child, result, ctx)
        child = child.treeNext
    }
}

private fun parseCellReference(node: ASTNode, ctx: ScopeAssignments): CellReferenceInfo? {
    // Look for:
    //   1. $this->cell('Name') or $this->_View->cell('Name')
    //   2. $this->cell('Name')->render('template')
    //   3. $cell = $this->cell('Name'); $cell->render('template')
    // A render() with no template renders the action's own template, so it is indexed like
    // a bare cell() call. The cell() call itself is left out when an indexed render() stands
    // for it: chained directly, or as the only later use of the variable it is assigned to.
    val methodName = getMethodName(node) ?: return null
    val offset = getMethodNameOffset(node) ?: return null
    if (methodName.equals("cell", ignoreCase = true)) {
        if (!isCellCall(node) || isReceiverOfIndexedRender(node, ctx) || isOnlyRenderedThroughVariable(node, ctx)) {
            return null
        }
        val cellNames = firstParameterValues(node, ctx)
        if (cellNames.isEmpty()) {
            return null
        }
        return CellReferenceInfo(methodName, cellNames, null, offset)
    }
    if (!methodName.equals("render", ignoreCase = true)) {
        return null
    }
    val receiver = node.firstChildNode ?: return null
    val cellCalls = when {
        receiver.isMethodReference() -> listOf(receiver)
        receiver.isVariable() -> assignedValueNodes(receiver, ctx)
        else -> emptyList()
    }.filter { it.isMethodReference() && isCellCall(it) }
    val cellNames = cellCalls.flatMap { firstParameterValues(it, ctx) }.distinct()
    val templates = renderTemplates(node, ctx)
    if (cellNames.isEmpty() || templates == null) {
        return null
    }
    return CellReferenceInfo(methodName, cellNames, templates.ifEmpty { null }, offset)
}

/**
 * The templates a render() call names: empty when it has no template argument, and null
 * when the argument does not resolve to any template name.
 */
private fun renderTemplates(renderNode: ASTNode, ctx: ScopeAssignments): List<String>? {
    val argument = firstParameterNode(renderNode) ?: return emptyList()
    return extractTemplateNames(argument, ctx).ifEmpty { null }
}

private fun isCellCall(node: ASTNode): Boolean {
    if (getMethodName(node)?.equals("cell", ignoreCase = true) != true) {
        return false
    }
    val receiver = node.firstChildNode ?: return false
    return when {
        receiver.isVariable() -> receiver.text == "\$this"
        receiver.isFieldReference() -> {
            val fieldReceiver = receiver.firstChildNode
            fieldReceiver != null && fieldReceiver.isVariable() && fieldReceiver.text == "\$this" &&
                getIdentifierText(receiver) == "_View"
        }
        else -> false
    }
}

private fun isReceiverOfIndexedRender(node: ASTNode, ctx: ScopeAssignments): Boolean {
    val parent = node.treeParent ?: return false
    return parent.isMethodReference() &&
        parent.firstChildNode == node &&
        getMethodName(parent)?.equals("render", ignoreCase = true) == true &&
        renderTemplates(parent, ctx) != null
}

// $cell = $this->cell('Name'), where every later use of $cell is an indexed $cell->render()
private fun isOnlyRenderedThroughVariable(node: ASTNode, ctx: ScopeAssignments): Boolean {
    val uses = laterUsesOfAssignedVariable(node) ?: return false
    return uses.isNotEmpty() && uses.all { isReceiverOfIndexedRender(it, ctx) }
}

private fun firstParameterValues(node: ASTNode, ctx: ScopeAssignments): List<String> {
    val parameter = firstParameterNode(node) ?: return emptyList()
    return extractTemplateNames(parameter, ctx)
}

private fun firstParameterNode(node: ASTNode): ASTNode? {
    var child = node.firstChildNode
    while (child != null) {
        if (child.isParameterList()) {
            var paramChild = child.firstChildNode
            while (paramChild != null) {
                if (paramChild.elementType != TokenType.WHITE_SPACE &&
                    paramChild.elementType != PhpTokenTypes.opCOMMA
                ) {
                    return paramChild
                }
                paramChild = paramChild.treeNext
            }
            return null
        }
        child = child.treeNext
    }
    return null
}

private fun getIdentifierText(node: ASTNode): String? {
    var child = node.firstChildNode
    while (child != null) {
        if (child.elementType == PhpTokenTypes.IDENTIFIER) {
            return child.text
        }
        child = child.treeNext
    }
    return null
}
