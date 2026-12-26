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
data class ScannedMethodCall(
    val methodName: String,
    val receiverText: String?,
    /**
     * All literal values the first parameter can take.
     */
    val firstParameterValues: List<String>,
    val offset: Int,
    val secondParameterValues: List<String> = emptyList(),
    /**
     * Offset of containing CLASS_METHOD node, or null outside one.
     */
    val containingMethodStartOffset: Int? = null
)

/**
 * An assignment of literal values to a field of `$this`.
 */
data class ScannedFieldAssignment(
    val fieldName: String,
    val receiverText: String?,
    /**
     * All literal values the assigned expression can take.
     */
    val assignedValues: List<String>,
    val offset: Int,
    /**
     * Offset of containing CLASS_METHOD node, or null outside one.
     */
    val containingMethodStartOffset: Int? = null,
    val containingMethodName: String? = null
)

/**
 * The calls of [methodName] at or below [node] whose first or second parameter has a literal value.
 */
internal fun findMethodCallsByName(
    node: ASTNode,
    methodName: String,
    scopeAssignments: ScopeAssignments
): List<ScannedMethodCall> {
    val result = mutableListOf<ScannedMethodCall>()
    findMethodCallsRecursive(node, methodName, result, scopeAssignments, null)
    return result
}

private fun findMethodCallsRecursive(
    node: ASTNode,
    targetMethodName: String,
    result: MutableList<ScannedMethodCall>,
    scopeAssignments: ScopeAssignments,
    containingMethodOffset: Int?
) {
    val currentMethodOffset = if (node.isClassMethod()) node.startOffset else containingMethodOffset

    if (node.isMethodReference()) {
        val methodCall = parseMethodCall(node, targetMethodName, scopeAssignments)
        if (methodCall != null) {
            result.add(methodCall.copy(containingMethodStartOffset = currentMethodOffset))
        }
    }

    node.forEachChild { child ->
        findMethodCallsRecursive(child, targetMethodName, result, scopeAssignments, currentMethodOffset)
    }
}

private fun parseMethodCall(
    node: ASTNode,
    targetMethodName: String,
    scopeAssignments: ScopeAssignments
): ScannedMethodCall? {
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
                            parameterValues = extractTemplateNames(parameter, scopeAssignments)
                        } else {
                            secondParameterValues = extractTemplateNames(parameter, scopeAssignments)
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
    return ScannedMethodCall(
        methodName = calledName,
        receiverText = receiverName,
        firstParameterValues = parameterValues,
        offset = node.startOffset,
        secondParameterValues = secondParameterValues,
    )
}

/**
 * The assignments to the field [fieldName] of `$this` at or below [node] that have a literal value.
 */
internal fun findFieldAssignments(
    node: ASTNode,
    fieldName: String,
    scopeAssignments: ScopeAssignments
): List<ScannedFieldAssignment> {
    val result = mutableListOf<ScannedFieldAssignment>()
    findFieldAssignmentsRecursive(node, fieldName, result, scopeAssignments, null, null)
    return result
}

private fun findFieldAssignmentsRecursive(
    node: ASTNode,
    targetFieldName: String,
    result: MutableList<ScannedFieldAssignment>,
    scopeAssignments: ScopeAssignments,
    containingMethodOffset: Int?,
    containingMethodName: String?
) {
    val isMethod = node.isClassMethod()
    val currentMethodOffset = if (isMethod) node.startOffset else containingMethodOffset
    val currentMethodName = if (isMethod) node.methodDeclaration()?.name else containingMethodName

    if (node.isAssignmentExpression()) {
        val fieldAssignment = parseFieldAssignment(node, targetFieldName, scopeAssignments)
        if (fieldAssignment != null) {
            result.add(fieldAssignment.copy(
                containingMethodStartOffset = currentMethodOffset,
                containingMethodName = currentMethodName,
            ))
        }
    }

    node.forEachChild { child ->
        findFieldAssignmentsRecursive(
            child,
            targetFieldName,
            result,
            scopeAssignments,
            currentMethodOffset,
            currentMethodName,
        )
    }
}

private fun parseFieldAssignment(
    node: ASTNode,
    targetFieldName: String,
    scopeAssignments: ScopeAssignments
): ScannedFieldAssignment? {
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
                assignedValues = extractTemplateNames(child, scopeAssignments)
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
    return ScannedFieldAssignment(
        fieldName = assignedName,
        receiverText = receiverName,
        assignedValues = assignedValues,
        offset = field.startOffset,
    )
}

/**
 * Get the method name from a METHOD_REFERENCE node
 */
internal fun methodNameOf(node: ASTNode): String? = methodIdentifierOf(node)?.text

/**
 * The offset of the method name in a METHOD_REFERENCE node.
 */
internal fun methodNameOffsetOf(node: ASTNode): Int? = methodIdentifierOf(node)?.startOffset

private fun methodIdentifierOf(node: ASTNode): ASTNode? =
    node.firstChildOrNull { it.elementType == PhpTokenTypes.IDENTIFIER }
