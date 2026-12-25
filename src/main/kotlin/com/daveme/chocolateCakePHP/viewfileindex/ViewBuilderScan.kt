package com.daveme.chocolateCakePHP.viewfileindex

import com.daveme.chocolateCakePHP.cake.extractTemplateNames
import com.daveme.chocolateCakePHP.cake.templatePathSetterMethods
import com.daveme.chocolateCakePHP.core.ScopeAssignments
import com.daveme.chocolateCakePHP.core.isClassMethod
import com.daveme.chocolateCakePHP.core.isMethodReference
import com.daveme.chocolateCakePHP.core.isParameterList
import com.daveme.chocolateCakePHP.core.isVariable
import com.daveme.chocolateCakePHP.core.methodDeclaration
import com.intellij.lang.ASTNode
import com.intellij.psi.TokenType
import com.jetbrains.php.lang.lexer.PhpTokenTypes

private val viewBuilderMethods = templatePathSetterMethods + setOf("setTemplate", "setLayout", "layout")

/**
 * A call on the view builder that sets a template, a layout or a template path.
 */
data class ViewBuilderCallInfo(
    val methodName: String,            // One of viewBuilderMethods, as spelled there
    val parameterValues: List<String>, // All literal names or paths the parameter can take
    val offset: Int,
    val containingMethodStartOffset: Int,  // Offset of containing CLASS_METHOD node
    val containingMethodName: String?,     // Name of the containing method, if any
    val methodNameOffset: Int             // Offset of the method name, so a reference resolves to this call
)

/**
 * A place in a method where code sets the template path.
 */
data class TemplatePathSetterInfo(
    val name: String,                  // The method called, or the field assigned
    val values: List<String>,          // All literal paths it can set
    val offset: Int,
    val containingMethodStartOffset: Int,
    val containingMethodName: String?
)

/**
 * The calls on `$this->viewBuilder()` at or below [node], in source order.
 */
internal fun findViewBuilderCalls(node: ASTNode, ctx: ScopeAssignments): List<ViewBuilderCallInfo> {
    val result = mutableListOf<ViewBuilderCallInfo>()
    findViewBuilderCallsRecursive(node, result, ctx, -1, null)
    return result
}

private fun findViewBuilderCallsRecursive(
    node: ASTNode,
    result: MutableList<ViewBuilderCallInfo>,
    ctx: ScopeAssignments,
    containingMethodOffset: Int,
    containingMethodName: String?
) {
    val isMethod = node.isClassMethod()
    val currentMethodOffset = if (isMethod) node.startOffset else containingMethodOffset
    val currentMethodName = if (isMethod) node.methodDeclaration()?.name else containingMethodName

    var child = node.firstChildNode
    while (child != null) {
        findViewBuilderCallsRecursive(child, result, ctx, currentMethodOffset, currentMethodName)
        child = child.treeNext
    }

    // Calls in a chain share a start offset, so the receivers go first to keep source order
    if (node.isMethodReference()) {
        val viewBuilderCall = parseViewBuilderCall(node, currentMethodOffset, currentMethodName, ctx)
        if (viewBuilderCall != null) {
            result.add(viewBuilderCall)
        }
    }
}

private fun parseViewBuilderCall(
    node: ASTNode,
    containingMethodOffset: Int,
    containingMethodName: String?,
    ctx: ScopeAssignments
): ViewBuilderCallInfo? {
    // Look for a view builder method whose receiver chain ends at $this->viewBuilder(),
    // through any setters:
    //   1. $this->viewBuilder()->setTemplate('name')
    //   2. $this->viewBuilder()->setLayout('name')->setTemplatePath('path')->setTemplate('name')
    //
    // Each call in a chain is returned separately to preserve state tracking behavior.
    //
    // AST structure:
    //   METHOD_REFERENCE (setTemplate)
    //     -> receiver: METHOD_REFERENCE (setTemplatePath)
    //         -> receiver: METHOD_REFERENCE (viewBuilder)
    //             -> receiver: VARIABLE ($this)

    val methodName = getMethodName(node)?.let { name ->
        viewBuilderMethods.firstOrNull { it.equals(name, ignoreCase = true) }
    } ?: return null  // Early exit for non-target methods

    var parameterValues: List<String> = emptyList()
    var receiverMethodRef: ASTNode? = null

    var child = node.firstChildNode
    while (child != null) {
        when {
            child.isMethodReference() -> {
                receiverMethodRef = child
            }
            child.isParameterList() -> {
                val significantChildren = mutableListOf<ASTNode>()
                var paramChild = child.firstChildNode
                while (paramChild != null) {
                    if (paramChild.elementType != TokenType.WHITE_SPACE &&
                        paramChild.elementType != PhpTokenTypes.opCOMMA
                    ) {
                        significantChildren.add(paramChild)
                    }
                    paramChild = paramChild.treeNext
                }
                if (significantChildren.size == 1) {
                    parameterValues = extractTemplateNames(significantChildren[0], ctx)
                }
            }
        }
        child = child.treeNext
    }

    if (receiverMethodRef == null || !isViewBuilderChain(receiverMethodRef)) {
        return null
    }
    val methodNameOffset = getMethodNameOffset(node) ?: return null

    return ViewBuilderCallInfo(
        methodName = methodName,
        parameterValues = parameterValues,
        offset = node.startOffset,
        containingMethodStartOffset = containingMethodOffset,
        containingMethodName = containingMethodName,
        methodNameOffset = methodNameOffset
    )
}

private fun isViewBuilderChain(node: ASTNode): Boolean {
    var current: ASTNode? = node
    while (current != null) {
        if (isViewBuilderMethodCall(current)) {
            return true
        }
        current = getReceiverMethodRef(current)
    }
    return false
}

/**
 * Get the receiver METHOD_REFERENCE from a METHOD_REFERENCE node
 */
private fun getReceiverMethodRef(node: ASTNode): ASTNode? {
    var child = node.firstChildNode
    while (child != null) {
        if (child.isMethodReference()) {
            return child
        }
        child = child.treeNext
    }
    return null
}

private fun isViewBuilderMethodCall(node: ASTNode): Boolean {
    var receiverVariable: String? = null
    var methodName: String? = null

    var child = node.firstChildNode
    while (child != null) {
        when {
            child.isVariable() -> {
                receiverVariable = child.text.removePrefix("$")
            }
            child.elementType == PhpTokenTypes.IDENTIFIER -> {
                methodName = child.text
            }
        }
        child = child.treeNext
    }

    return receiverVariable == "this" && methodName.equals("viewBuilder", ignoreCase = true)
}
