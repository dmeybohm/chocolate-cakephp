package com.daveme.chocolateCakePHP.view.template.index

import com.daveme.chocolateCakePHP.php.TemplateNameContext
import com.daveme.chocolateCakePHP.php.isAssignmentExpression
import com.daveme.chocolateCakePHP.php.isClassMethod
import com.daveme.chocolateCakePHP.php.isExpressionNode
import com.daveme.chocolateCakePHP.php.isFieldReference
import com.daveme.chocolateCakePHP.php.isMethodReference
import com.daveme.chocolateCakePHP.php.isModifierList
import com.daveme.chocolateCakePHP.php.isParameterList
import com.daveme.chocolateCakePHP.php.isVariable
import com.daveme.chocolateCakePHP.view.template.extractTemplateNames
import com.intellij.lang.ASTNode
import com.intellij.psi.TokenType
import com.jetbrains.php.lang.lexer.PhpTokenTypes

// Data structures for AST-level parsing
data class MethodCallInfo(
    val methodName: String,
    val receiverText: String?,
    val firstParameterValues: List<String>,  // All literal values the first parameter can take
    val offset: Int,
    val secondParameterValues: List<String> = emptyList(),
    val containingMethodStartOffset: Int = -1  // Offset of containing CLASS_METHOD node, or -1 outside one
)

data class MethodInfo(
    val name: String,
    val isPublic: Boolean,
    val offset: Int
)

data class FieldAssignmentInfo(
    val fieldName: String,
    val receiverText: String?,
    val assignedValues: List<String>,  // All literal values the assigned expression can take
    val offset: Int,
    val containingMethodStartOffset: Int = -1,  // Offset of containing CLASS_METHOD node, or -1 outside one
    val containingMethodName: String? = null    // Name of the containing method, if any
)

// AST-based parsing implementation (tested and proven)
internal fun findMethodCallsByName(node: ASTNode, methodName: String, ctx: TemplateNameContext): List<MethodCallInfo> {
    val result = mutableListOf<MethodCallInfo>()
    findMethodCallsRecursive(node, methodName, result, ctx, -1)
    return result
}

private fun findMethodCallsRecursive(
    node: ASTNode,
    targetMethodName: String,
    result: MutableList<MethodCallInfo>,
    ctx: TemplateNameContext,
    containingMethodOffset: Int
) {
    val currentMethodOffset = if (node.isClassMethod()) node.startOffset else containingMethodOffset

    // Check if this node represents a method reference
    if (isMethodReference(node)) {
        val methodCall = parseMethodCall(node, targetMethodName, ctx)
        if (methodCall != null) {
            result.add(methodCall.copy(containingMethodStartOffset = currentMethodOffset))
        }
    }

    // Recursively check child nodes - avoid toList() allocation
    var child = node.firstChildNode
    while (child != null) {
        findMethodCallsRecursive(child, targetMethodName, result, ctx, currentMethodOffset)
        child = child.treeNext
    }
}

private fun isMethodReference(node: ASTNode): Boolean {
    return node.isMethodReference()
}

private fun parseMethodCall(node: ASTNode, targetMethodName: String, ctx: TemplateNameContext): MethodCallInfo? {
    // Look for VARIABLE, arrow, identifier, parameter list pattern
    var receiverName: String? = null
    var methodName: String? = null
    var parameterValues: List<String> = emptyList()
    var secondParameterValues: List<String> = emptyList()

    // Parse structure based on AST: VARIABLE -> arrow -> identifier -> (...) - avoid toList()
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
                    // Skip whitespace and commas to find the actual parameters
                    if (paramChild.elementType != TokenType.WHITE_SPACE && paramChild.elementType != PhpTokenTypes.opCOMMA) {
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

    // Only return if method name matches target and we have all required parts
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

internal fun findMethodDeclarations(node: ASTNode): List<MethodInfo> {
    val result = mutableListOf<MethodInfo>()
    findMethodDeclarationsRecursive(node, result)
    return result
}

private fun findMethodDeclarationsRecursive(node: ASTNode, result: MutableList<MethodInfo>) {
    // Check if this node represents a method declaration
    if (isMethodDeclaration(node)) {
        val methodInfo = parseMethodDeclaration(node)
        if (methodInfo != null) {
            result.add(methodInfo)
        }
    }

    // Recursively check child nodes - avoid toList() allocation
    var child = node.firstChildNode
    while (child != null) {
        findMethodDeclarationsRecursive(child, result)
        child = child.treeNext
    }
}

private fun isMethodDeclaration(node: ASTNode): Boolean {
    return node.isClassMethod()
}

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

internal fun findFieldAssignments(node: ASTNode, fieldName: String, ctx: TemplateNameContext): List<FieldAssignmentInfo> {
    val result = mutableListOf<FieldAssignmentInfo>()
    findFieldAssignmentsRecursive(node, fieldName, result, ctx, -1, null)
    return result
}

private fun findFieldAssignmentsRecursive(
    node: ASTNode,
    targetFieldName: String,
    result: MutableList<FieldAssignmentInfo>,
    ctx: TemplateNameContext,
    containingMethodOffset: Int,
    containingMethodName: String?
) {
    val isMethod = node.isClassMethod()
    val currentMethodOffset = if (isMethod) node.startOffset else containingMethodOffset
    val currentMethodName = if (isMethod) parseMethodDeclaration(node)?.name else containingMethodName

    // Check if this node represents an assignment expression
    if (node.isAssignmentExpression()) {
        val fieldAssignment = parseFieldAssignment(node, targetFieldName, ctx)
        if (fieldAssignment != null) {
            result.add(fieldAssignment.copy(
                containingMethodStartOffset = currentMethodOffset,
                containingMethodName = currentMethodName
            ))
        }
    }

    // Recursively check child nodes
    var child = node.firstChildNode
    while (child != null) {
        findFieldAssignmentsRecursive(child, targetFieldName, result, ctx, currentMethodOffset, currentMethodName)
        child = child.treeNext
    }
}

private fun parseFieldAssignment(node: ASTNode, targetFieldName: String, ctx: TemplateNameContext): FieldAssignmentInfo? {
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

    // Parse the field reference to ensure it's the target field of $this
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
