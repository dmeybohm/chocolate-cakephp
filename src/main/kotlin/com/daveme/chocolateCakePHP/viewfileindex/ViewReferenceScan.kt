package com.daveme.chocolateCakePHP.viewfileindex

import com.daveme.chocolateCakePHP.cake.extractTemplateNames
import com.daveme.chocolateCakePHP.core.ScopeAssignments
import com.daveme.chocolateCakePHP.core.isAssignmentExpression
import com.daveme.chocolateCakePHP.core.isClassMethod
import com.daveme.chocolateCakePHP.core.isExpressionNode
import com.daveme.chocolateCakePHP.core.isFieldReference
import com.daveme.chocolateCakePHP.core.isMethodReference
import com.daveme.chocolateCakePHP.core.isModifierList
import com.daveme.chocolateCakePHP.core.isParameterList
import com.daveme.chocolateCakePHP.core.isVariable
import com.intellij.lang.ASTNode
import com.intellij.psi.TokenType
import com.jetbrains.php.lang.lexer.PhpTokenTypes

/**
 * A method call on a plain variable, with the literal values of its first two parameters.
 */
data class MethodCallInfo(
    val methodName: String,
    val receiverText: String?,
    val firstParameterValues: List<String>,  // All literal values the first parameter can take
    val offset: Int,
    val secondParameterValues: List<String> = emptyList(),
    val containingMethodStartOffset: Int = -1  // Offset of containing CLASS_METHOD node, or -1 outside one
)

/**
 * A method declaration.
 */
data class MethodInfo(
    val name: String,
    val isPublic: Boolean,
    val offset: Int
)

/**
 * An assignment of literal values to a field of `$this`.
 */
data class FieldAssignmentInfo(
    val fieldName: String,
    val receiverText: String?,
    val assignedValues: List<String>,  // All literal values the assigned expression can take
    val offset: Int,
    val containingMethodStartOffset: Int = -1,  // Offset of containing CLASS_METHOD node, or -1 outside one
    val containingMethodName: String? = null    // Name of the containing method, if any
)

/**
 * The calls of [methodName] at or below [node] whose first or second parameter has a literal value.
 */
internal fun findMethodCallsByName(node: ASTNode, methodName: String, ctx: ScopeAssignments): List<MethodCallInfo> {
    val result = mutableListOf<MethodCallInfo>()
    findMethodCallsRecursive(node, methodName, result, ctx, -1)
    return result
}

private fun findMethodCallsRecursive(
    node: ASTNode,
    targetMethodName: String,
    result: MutableList<MethodCallInfo>,
    ctx: ScopeAssignments,
    containingMethodOffset: Int
) {
    val currentMethodOffset = if (node.isClassMethod()) node.startOffset else containingMethodOffset

    if (isMethodReference(node)) {
        val methodCall = parseMethodCall(node, targetMethodName, ctx)
        if (methodCall != null) {
            result.add(methodCall.copy(containingMethodStartOffset = currentMethodOffset))
        }
    }

    // Walked by sibling, here and in the other scans, to not allocate a list for every node:
    var child = node.firstChildNode
    while (child != null) {
        findMethodCallsRecursive(child, targetMethodName, result, ctx, currentMethodOffset)
        child = child.treeNext
    }
}

private fun isMethodReference(node: ASTNode): Boolean {
    return node.isMethodReference()
}

private fun parseMethodCall(node: ASTNode, targetMethodName: String, ctx: ScopeAssignments): MethodCallInfo? {
    var receiverName: String? = null
    var methodName: String? = null
    var parameterValues: List<String> = emptyList()
    var secondParameterValues: List<String> = emptyList()

    var child = node.firstChildNode
    while (child != null) {
        when {
            child.isVariable() -> {
                receiverName = child.text.removePrefix("$")
            }
            child.elementType == PhpTokenTypes.IDENTIFIER -> {
                methodName = child.text
            }
            child.isParameterList() -> {
                // The first parameter names the view or element, and render()'s second the layout:
                var parameterIndex = 0
                var paramChild = child.firstChildNode
                while (paramChild != null && parameterIndex < 2) {
                    if (paramChild.elementType != TokenType.WHITE_SPACE &&
                        paramChild.elementType != PhpTokenTypes.opCOMMA
                    ) {
                        if (parameterIndex == 0) {
                            parameterValues = extractTemplateNames(paramChild, ctx)
                        } else {
                            secondParameterValues = extractTemplateNames(paramChild, ctx)
                        }
                        parameterIndex++
                    }
                    paramChild = paramChild.treeNext
                }
            }
        }
        child = child.treeNext
    }

    if (methodName?.equals(targetMethodName, ignoreCase = true) == true &&
        receiverName != null && (parameterValues.isNotEmpty() || secondParameterValues.isNotEmpty())) {
        return MethodCallInfo(
            methodName = methodName,
            receiverText = receiverName,
            firstParameterValues = parameterValues,
            offset = node.startOffset,
            secondParameterValues = secondParameterValues
        )
    }

    return null
}

/**
 * The method declarations at or below [node].
 */
internal fun findMethodDeclarations(node: ASTNode): List<MethodInfo> {
    val result = mutableListOf<MethodInfo>()
    findMethodDeclarationsRecursive(node, result)
    return result
}

private fun findMethodDeclarationsRecursive(node: ASTNode, result: MutableList<MethodInfo>) {
    if (isMethodDeclaration(node)) {
        val methodInfo = parseMethodDeclaration(node)
        if (methodInfo != null) {
            result.add(methodInfo)
        }
    }

    var child = node.firstChildNode
    while (child != null) {
        findMethodDeclarationsRecursive(child, result)
        child = child.treeNext
    }
}

private fun isMethodDeclaration(node: ASTNode): Boolean {
    return node.isClassMethod()
}

/**
 * The method [node] declares, or null when it has no name.
 */
internal fun parseMethodDeclaration(node: ASTNode): MethodInfo? {
    var isPublic = true  // PHP default visibility is public if unspecified
    var methodName: String? = null

    var child = node.firstChildNode
    while (child != null) {
        when {
            child.isModifierList() -> {
                var m = child.firstChildNode
                while (m != null) {
                    when (m.elementType) {
                        PhpTokenTypes.kwPUBLIC    -> isPublic = true
                        PhpTokenTypes.kwPRIVATE,
                        PhpTokenTypes.kwPROTECTED -> isPublic = false
                    }
                    m = m.treeNext
                }
            }
            child.elementType == PhpTokenTypes.IDENTIFIER -> methodName = child.text
        }
        child = child.treeNext
    }

    return methodName?.let {
        MethodInfo(name = it, isPublic = isPublic, offset = node.startOffset)
    }
}

/**
 * The assignments to the field [fieldName] of `$this` at or below [node] that have a literal value.
 */
internal fun findFieldAssignments(node: ASTNode, fieldName: String, ctx: ScopeAssignments): List<FieldAssignmentInfo> {
    val result = mutableListOf<FieldAssignmentInfo>()
    findFieldAssignmentsRecursive(node, fieldName, result, ctx, -1, null)
    return result
}

private fun findFieldAssignmentsRecursive(
    node: ASTNode,
    targetFieldName: String,
    result: MutableList<FieldAssignmentInfo>,
    ctx: ScopeAssignments,
    containingMethodOffset: Int,
    containingMethodName: String?
) {
    val isMethod = node.isClassMethod()
    val currentMethodOffset = if (isMethod) node.startOffset else containingMethodOffset
    val currentMethodName = if (isMethod) parseMethodDeclaration(node)?.name else containingMethodName

    if (node.isAssignmentExpression()) {
        val fieldAssignment = parseFieldAssignment(node, targetFieldName, ctx)
        if (fieldAssignment != null) {
            result.add(fieldAssignment.copy(
                containingMethodStartOffset = currentMethodOffset,
                containingMethodName = currentMethodName
            ))
        }
    }

    var child = node.firstChildNode
    while (child != null) {
        findFieldAssignmentsRecursive(child, targetFieldName, result, ctx, currentMethodOffset, currentMethodName)
        child = child.treeNext
    }
}

private fun parseFieldAssignment(node: ASTNode, targetFieldName: String, ctx: ScopeAssignments): FieldAssignmentInfo? {
    // Look for: $this->view = 'template_name'   (or a ternary / match of template names)
    // AST structure: ASSIGNMENT_EXPRESSION -> FIELD_REFERENCE (left) -> "=" -> <expression> (right)
    var fieldReference: ASTNode? = null
    var assignedValues: List<String> = emptyList()

    var child = node.firstChildNode
    while (child != null) {
        when {
            fieldReference == null && child.isFieldReference() -> {
                fieldReference = child
            }
            fieldReference != null && isExpressionNode(child) -> {
                assignedValues = extractTemplateNames(child, ctx)
            }
        }
        child = child.treeNext
    }

    if (fieldReference != null && assignedValues.isNotEmpty()) {
        var receiverName: String? = null
        var fieldName: String? = null

        var refChild = fieldReference.firstChildNode
        while (refChild != null) {
            when {
                refChild.isVariable() -> {
                    receiverName = refChild.text.removePrefix("$")
                }
                refChild.elementType == PhpTokenTypes.IDENTIFIER -> {
                    fieldName = refChild.text
                }
            }
            refChild = refChild.treeNext
        }

        if (receiverName == "this" && fieldName?.equals(targetFieldName, ignoreCase = true) == true) {
            return FieldAssignmentInfo(
                fieldName = fieldName,
                receiverText = receiverName,
                assignedValues = assignedValues,
                offset = fieldReference.startOffset
            )
        }
    }

    return null
}

/**
 * Get the method name from a METHOD_REFERENCE node
 */
internal fun getMethodName(node: ASTNode): String? {
    var child = node.firstChildNode
    while (child != null) {
        if (child.elementType == PhpTokenTypes.IDENTIFIER) {
            return child.text
        }
        child = child.treeNext
    }
    return null
}

/**
 * The offset of the method name in a METHOD_REFERENCE node.
 */
internal fun getMethodNameOffset(node: ASTNode): Int? {
    var child = node.firstChildNode
    while (child != null) {
        if (child.elementType == PhpTokenTypes.IDENTIFIER) {
            return child.startOffset
        }
        child = child.treeNext
    }
    return null
}
