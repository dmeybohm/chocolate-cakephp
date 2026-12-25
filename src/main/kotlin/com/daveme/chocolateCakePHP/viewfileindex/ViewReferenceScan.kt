package com.daveme.chocolateCakePHP.viewfileindex

import com.daveme.chocolateCakePHP.cake.extractTemplateNames
import com.daveme.chocolateCakePHP.core.ScopeAssignments
import com.daveme.chocolateCakePHP.core.firstChildOrNull
import com.daveme.chocolateCakePHP.core.forEachChild
import com.daveme.chocolateCakePHP.core.isAssignmentExpression
import com.daveme.chocolateCakePHP.core.isClassMethod
import com.daveme.chocolateCakePHP.core.isExpressionNode
import com.daveme.chocolateCakePHP.core.isFieldReference
import com.daveme.chocolateCakePHP.core.isMethodReference
import com.daveme.chocolateCakePHP.core.isParameterList
import com.daveme.chocolateCakePHP.core.isVariable
import com.daveme.chocolateCakePHP.core.methodDeclaration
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

    node.forEachChild { child ->
        findMethodCallsRecursive(child, targetMethodName, result, ctx, currentMethodOffset)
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

    node.forEachChild { child ->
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
                child.forEachChild { parameter ->
                    if (parameterIndex < 2 &&
                        parameter.elementType != TokenType.WHITE_SPACE &&
                        parameter.elementType != PhpTokenTypes.opCOMMA
                    ) {
                        if (parameterIndex == 0) {
                            parameterValues = extractTemplateNames(parameter, ctx)
                        } else {
                            secondParameterValues = extractTemplateNames(parameter, ctx)
                        }
                        parameterIndex++
                    }
                }
            }
        }
    }

    val calledName = methodName?.takeIf { it.equals(targetMethodName, ignoreCase = true) } ?: return null
    if (receiverName == null || (parameterValues.isEmpty() && secondParameterValues.isEmpty())) {
        return null
    }
    return MethodCallInfo(
        methodName = calledName,
        receiverText = receiverName,
        firstParameterValues = parameterValues,
        offset = node.startOffset,
        secondParameterValues = secondParameterValues
    )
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
    val currentMethodName = if (isMethod) node.methodDeclaration()?.name else containingMethodName

    if (node.isAssignmentExpression()) {
        val fieldAssignment = parseFieldAssignment(node, targetFieldName, ctx)
        if (fieldAssignment != null) {
            result.add(fieldAssignment.copy(
                containingMethodStartOffset = currentMethodOffset,
                containingMethodName = currentMethodName
            ))
        }
    }

    node.forEachChild { child ->
        findFieldAssignmentsRecursive(child, targetFieldName, result, ctx, currentMethodOffset, currentMethodName)
    }
}

private fun parseFieldAssignment(node: ASTNode, targetFieldName: String, ctx: ScopeAssignments): FieldAssignmentInfo? {
    // Look for: $this->view = 'template_name'   (or a ternary / match of template names)
    // AST structure: ASSIGNMENT_EXPRESSION -> FIELD_REFERENCE (left) -> "=" -> <expression> (right)
    var fieldReference: ASTNode? = null
    var assignedValues: List<String> = emptyList()

    node.forEachChild { child ->
        when {
            fieldReference == null && child.isFieldReference() -> {
                fieldReference = child
            }
            fieldReference != null && isExpressionNode(child) -> {
                assignedValues = extractTemplateNames(child, ctx)
            }
        }
    }

    val field = fieldReference ?: return null
    if (assignedValues.isEmpty()) {
        return null
    }

    var receiverName: String? = null
    var fieldName: String? = null
    field.forEachChild { child ->
        when {
            child.isVariable() -> receiverName = child.text.removePrefix("$")
            child.elementType == PhpTokenTypes.IDENTIFIER -> fieldName = child.text
        }
    }

    val assignedName = fieldName?.takeIf { it.equals(targetFieldName, ignoreCase = true) } ?: return null
    if (receiverName != "this") {
        return null
    }
    return FieldAssignmentInfo(
        fieldName = assignedName,
        receiverText = receiverName,
        assignedValues = assignedValues,
        offset = field.startOffset
    )
}

/**
 * Get the method name from a METHOD_REFERENCE node
 */
internal fun getMethodName(node: ASTNode): String? = methodIdentifierOf(node)?.text

/**
 * The offset of the method name in a METHOD_REFERENCE node.
 */
internal fun getMethodNameOffset(node: ASTNode): Int? = methodIdentifierOf(node)?.startOffset

private fun methodIdentifierOf(node: ASTNode): ASTNode? =
    node.firstChildOrNull { it.elementType == PhpTokenTypes.IDENTIFIER }
