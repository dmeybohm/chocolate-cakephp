package com.daveme.chocolateCakePHP.core

import com.intellij.lang.ASTNode
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.lexer.PhpTokenTypes
import com.jetbrains.php.lang.psi.elements.AssignmentExpression
import com.jetbrains.php.lang.psi.elements.Function
import com.jetbrains.php.lang.psi.elements.SelfAssignmentExpression
import com.jetbrains.php.lang.psi.elements.Variable

/**
 * The plain `$name = <expr>` assignments that textually precede a use of `$name` in the same
 * scope (method, function, closure, or file), in source order. `$this` has none.
 */
fun precedingAssignments(variable: Variable): List<AssignmentExpression> {
    val name = variable.name
    if (name == "this") {
        return emptyList()
    }
    val scope: PsiElement = PsiTreeUtil.getParentOfType(variable, Function::class.java)
        ?: variable.containingFile
        ?: return emptyList()
    val useOffset = variable.textRange.startOffset

    return PsiTreeUtil.findChildrenOfType(scope, AssignmentExpression::class.java)
        .filter { assignment ->
            assignment !is SelfAssignmentExpression &&
                (assignment.variable as? Variable)?.name == name &&
                assignment.textRange.startOffset < useOffset &&
                PsiTreeUtil.getParentOfType(assignment, Function::class.java) == (scope as? Function)
        }
        .sortedBy { it.textRange.startOffset }
}

/**
 * The plain `$name = <expr>` assignments of each scope (method, function, closure, or the
 * file itself) of one file, read once for each scope, so that resolving several variables in
 * one method only scans that method once. An instance is not shared between files, so
 * concurrent indexing of different files never shares state.
 */
internal class ScopeAssignments {
    val assignmentsByScope = HashMap<ASTNode, Map<String, List<ASTNode>>>()
}

/**
 * The nearest enclosing method, function or closure, or the file root.
 */
private fun scopeNodeOf(node: ASTNode): ASTNode {
    var current = node
    while (true) {
        val parent = current.treeParent ?: return current
        if (parent.isScopeNode()) {
            return parent
        }
        current = parent
    }
}

/**
 * All `$name = <expr>` assignments directly within a scope, grouped by variable name and
 * kept in document order. Nested scopes (closures, functions, methods) are not entered.
 * SELF_ASSIGNMENT_EXPRESSION (`.=`, `+=`, ...) is a different element type and is skipped
 * by isAssignmentExpression().
 */
private fun collectAssignmentsInScope(scope: ASTNode): Map<String, List<ASTNode>> {
    val result = HashMap<String, MutableList<ASTNode>>()
    collectAssignmentsRecursive(scope, result)
    return result
}

private fun collectAssignmentsRecursive(node: ASTNode, result: MutableMap<String, MutableList<ASTNode>>) {
    if (node.isAssignmentExpression()) {
        val target = firstExpressionChild(node)
        if (target != null && target.isVariable()) {
            val name = target.text.removePrefix("$")
            result.getOrPut(name) { mutableListOf() }.add(node)
        }
    }
    var child = node.firstChildNode
    while (child != null) {
        if (!child.isScopeNode()) {
            collectAssignmentsRecursive(child, result)
        }
        child = child.treeNext
    }
}

/**
 * The right-hand side of an ASSIGNMENT_EXPRESSION: the first expression after "=".
 */
private fun assignmentValueNode(assignment: ASTNode): ASTNode? {
    var afterAssign = false
    var child = assignment.firstChildNode
    while (child != null) {
        if (child.elementType == PhpTokenTypes.opASGN) {
            afterAssign = true
        } else if (afterAssign && isExpressionNode(child)) {
            return child
        }
        child = child.treeNext
    }
    return null
}

private fun firstExpressionChild(node: ASTNode): ASTNode? {
    var child = node.firstChildNode
    while (child != null) {
        if (isExpressionNode(child)) {
            return child
        }
        child = child.treeNext
    }
    return null
}

// Composite nodes are expressions; leaf tokens (operators, whitespace, comments) are not.
internal fun isExpressionNode(node: ASTNode): Boolean {
    return node.firstChildNode != null
}

/**
 * The right-hand sides of the plain `$name = <expr>` assignments that textually precede a use
 * of `$name` in the same scope, in document order. All preceding assignments count, so
 * assignments in both branches of an if/else are found; a stale earlier value after a
 * sequential reassignment is included too, which is preferred over missing a branch.
 *
 * Not found: `$this`, method parameters, properties, `.=` and other compound assignments, or
 * anything assigned in a nested closure. Arrow functions (`fn() => ...`) are treated as their
 * own scope like closures, so a variable assigned in the enclosing method is not found inside
 * one even though PHP captures it by value. This is a known simplification.
 */
internal fun assignedValueNodes(variableNode: ASTNode, ctx: ScopeAssignments): List<ASTNode> {
    // The text of a braced variable in a string is not `$name`:
    val name = variableNode.plainVariableName() ?: variableNode.text.removePrefix("$")
    if (name == "this") {
        return emptyList()
    }
    val scope = scopeNodeOf(variableNode)
    val assignmentsByName = ctx.assignmentsByScope.getOrPut(scope) { collectAssignmentsInScope(scope) }
    val assignments = assignmentsByName[name] ?: return emptyList()
    return assignments
        .takeWhile { it.startOffset < variableNode.startOffset }
        .mapNotNull { assignmentValueNode(it) }
}

/**
 * The uses of `$name` after a plain `$name = <valueNode>` assignment in the same scope, in
 * document order, or null when [valueNode] is not the right-hand side of one.
 */
internal fun laterUsesOfAssignedVariable(valueNode: ASTNode): List<ASTNode>? {
    val assignment = valueNode.treeParent ?: return null
    if (!assignment.isAssignmentExpression() || assignmentValueNode(assignment) != valueNode) {
        return null
    }
    val target = firstExpressionChild(assignment)?.takeIf { it.isVariable() } ?: return null
    if (target.text == "\$this") {
        return null
    }
    val result = mutableListOf<ASTNode>()
    collectVariableUses(scopeNodeOf(assignment), target.text, assignment.startOffset + assignment.textLength, result)
    return result
}

private fun collectVariableUses(node: ASTNode, variableText: String, after: Int, result: MutableList<ASTNode>) {
    if (node.isVariable()) {
        // The variable's own token is also a VARIABLE, so stop at the outer node
        if (node.text == variableText && node.startOffset >= after) {
            result.add(node)
        }
        return
    }
    var child = node.firstChildNode
    while (child != null) {
        if (!child.isScopeNode()) {
            collectVariableUses(child, variableText, after, result)
        }
        child = child.treeNext
    }
}
