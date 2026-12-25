package com.daveme.chocolateCakePHP.core

import com.intellij.lang.ASTNode
import com.intellij.psi.PsiComment
import com.intellij.psi.TokenType
import com.jetbrains.php.lang.lexer.PhpTokenTypes
import com.jetbrains.php.lang.parser.PhpElementTypes

/**
 * The syntactic parts of a METHOD_REFERENCE node such as `$this->set('a', $b)`.
 *
 * [receiverName] is the bare variable name of the receiver ("this" for `$this->...`), or null
 * when the receiver is not a plain variable (for example `$this->Html->link(...)`, whose
 * receiver is a field reference). [parameters] are the significant children of the
 * PARAMETER_LIST: whitespace and commas are dropped, everything else is kept in order.
 */
data class MethodCallParts(
    val node: ASTNode,
    val receiverName: String?,
    val methodName: String?,
    val parameters: List<ASTNode>
) {
    /**
     * True for `$this->name(...)`; the method name is compared ignoring case, as PHP does.
     */
    fun isThisCall(name: String): Boolean =
        receiverName == "this" && methodName?.equals(name, ignoreCase = true) == true
}

/**
 * Significant children of a PARAMETER_LIST node (no whitespace, comments or commas).
 */
fun ASTNode.parameterNodes(): List<ASTNode> {
    val result = mutableListOf<ASTNode>()
    forEachChild { child ->
        if (child.elementType != TokenType.WHITE_SPACE &&
            child.elementType != PhpTokenTypes.opCOMMA &&
            child.psi !is PsiComment
        ) {
            result.add(child)
        }
    }
    return result
}

/**
 * Reads receiver, method name and parameters of a METHOD_REFERENCE; null for any other node.
 */
fun ASTNode.readMethodCall(): MethodCallParts? {
    if (!isMethodReference()) {
        return null
    }
    var receiverName: String? = null
    var methodName: String? = null
    var parameters: List<ASTNode> = emptyList()
    forEachChild { child ->
        when {
            child.isVariable() -> receiverName = child.text.removePrefix("$")
            child.elementType == PhpTokenTypes.IDENTIFIER -> methodName = child.text
            child.isParameterList() -> parameters = child.parameterNodes()
        }
    }
    return MethodCallParts(this, receiverName, methodName, parameters)
}

/**
 * Every METHOD_REFERENCE at or below this node, in document order, whose parts satisfy
 * [predicate]. Nested calls inside a matching call's arguments are visited too.
 */
fun ASTNode.collectMethodCalls(predicate: (MethodCallParts) -> Boolean): List<MethodCallParts> {
    val result = mutableListOf<MethodCallParts>()
    collectMethodCallsInto(this, result, predicate)
    return result
}

private fun collectMethodCallsInto(
    node: ASTNode,
    result: MutableList<MethodCallParts>,
    predicate: (MethodCallParts) -> Boolean
) {
    val parts = node.readMethodCall()
    if (parts != null && predicate(parts)) {
        result.add(parts)
    }
    node.forEachChild { child ->
        collectMethodCallsInto(child, result, predicate)
    }
}

/**
 * A method declaration, by its CLASS_METHOD node.
 */
data class MethodDeclaration(
    val node: ASTNode,
    val name: String,
    val isPublic: Boolean
) {
    val offset: Int
        get() = node.startOffset
}

/**
 * The method declarations at or below this node, in document order.
 */
fun ASTNode.methodDeclarations(): List<MethodDeclaration> {
    val result = mutableListOf<MethodDeclaration>()
    collectMethodDeclarationsInto(this, result)
    return result
}

private fun collectMethodDeclarationsInto(node: ASTNode, result: MutableList<MethodDeclaration>) {
    node.methodDeclaration()?.let { result.add(it) }
    node.forEachChild { child ->
        collectMethodDeclarationsInto(child, result)
    }
}

/**
 * The method this node declares, or null when it declares none or has no name.
 */
fun ASTNode.methodDeclaration(): MethodDeclaration? {
    if (!isClassMethod()) {
        return null
    }
    var isPublic = true  // PHP default visibility is public if unspecified
    var methodName: String? = null

    forEachChild { child ->
        when {
            child.isModifierList() -> {
                child.forEachChild { modifier ->
                    when (modifier.elementType) {
                        PhpTokenTypes.kwPUBLIC -> isPublic = true
                        PhpTokenTypes.kwPRIVATE,
                        PhpTokenTypes.kwPROTECTED -> isPublic = false
                    }
                }
            }
            child.elementType == PhpTokenTypes.IDENTIFIER -> methodName = child.text
        }
    }

    return methodName?.let { MethodDeclaration(node = this, name = it, isPublic = isPublic) }
}

/**
 * True for a `compact(...)` function call (name compared ignoring case, leading backslash allowed).
 */
fun ASTNode.isCompactCall(): Boolean {
    if (!isFunctionCall()) {
        return false
    }
    forEachChild { child ->
        if (child.isParameterList()) {
            return false
        }
        if (child.text.trim().removePrefix("\\").equals("compact", ignoreCase = true)) {
            return true
        }
    }
    return false
}

private fun ASTNode.isModifierList() = this.elementType == PhpElementTypes.MODIFIER_LIST
