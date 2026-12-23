package com.daveme.chocolateCakePHP.view.template.index

import com.daveme.chocolateCakePHP.php.TemplateNameContext
import com.daveme.chocolateCakePHP.view.template.extractTemplateNames
import com.daveme.chocolateCakePHP.view.template.templatePathSetterMethods
import com.daveme.chocolateCakePHP.php.isClassMethod
import com.daveme.chocolateCakePHP.php.isMethodReference
import com.daveme.chocolateCakePHP.php.isParameterList
import com.daveme.chocolateCakePHP.php.isVariable
import com.intellij.lang.ASTNode
import com.intellij.psi.TokenType
import com.jetbrains.php.lang.lexer.PhpTokenTypes

private val viewBuilderMethods = templatePathSetterMethods + setOf("setTemplate", "setLayout", "layout")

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

internal fun findViewBuilderCalls(node: ASTNode, ctx: TemplateNameContext): List<ViewBuilderCallInfo> {
    val result = mutableListOf<ViewBuilderCallInfo>()
    findViewBuilderCallsRecursive(node, result, ctx, -1, null)
    return result
}

private fun findViewBuilderCallsRecursive(
    node: ASTNode,
    result: MutableList<ViewBuilderCallInfo>,
    ctx: TemplateNameContext,
    containingMethodOffset: Int,
    containingMethodName: String?
) {
    // Track when we enter a CLASS_METHOD
    val isMethod = node.isClassMethod()
    val currentMethodOffset = if (isMethod) node.startOffset else containingMethodOffset
    val currentMethodName = if (isMethod) parseMethodDeclaration(node)?.name else containingMethodName

    // Recursively check child nodes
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
    ctx: TemplateNameContext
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

    // Quick check: get method name first for early rejection
    val methodName = getMethodName(node)?.let { name ->
        viewBuilderMethods.firstOrNull { it.equals(name, ignoreCase = true) }
    } ?: return null  // Early exit for non-target methods

    // Now parse the rest of the structure
    var parameterValues: List<String> = emptyList()
    var receiverMethodRef: ASTNode? = null

    // Parse the outer method reference
    var child = node.firstChildNode
    while (child != null) {
        when {
            child.isMethodReference() -> {
                receiverMethodRef = child
            }
            child.isParameterList() -> {
                // Extract single string parameter
                val significantChildren = mutableListOf<ASTNode>()
                var paramChild = child.firstChildNode
                while (paramChild != null) {
                    if (paramChild.elementType != TokenType.WHITE_SPACE && paramChild.elementType != PhpTokenTypes.opCOMMA) {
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

    // Use passed-in offset instead of walking up tree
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
    // Check if this is a METHOD_REFERENCE with name "viewBuilder" and receiver "$this"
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
