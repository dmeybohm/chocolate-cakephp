package com.daveme.chocolateCakePHP.core

import com.intellij.lang.ASTNode
import com.intellij.psi.PsiComment
import com.intellij.psi.TokenType
import com.jetbrains.php.lang.lexer.PhpTokenTypes
import com.jetbrains.php.lang.parser.PhpElementTypes
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

// These element types are recognized by their debug names, not by the fields of PhpElementTypes. The
// plugin verifier reports a field as unresolved if JetBrains moves it to another class, and the names
// are the same in every version of the PHP plugin.
private const val VARIABLE = "VARIABLE"
private const val CLASS = "CLASS"
private const val CLASS_METHOD = "CLASS_METHOD"
private const val IDENTIFIER = "IDENTIFIER"
private const val FUNCTION = "FUNCTION"

/**
 * Compares two strings by matching only alphabetic characters, case-insensitively.
 * Non-alphabetic characters are ignored. Does not allocate memory during comparison.
 *
 * Examples:
 * - "VARIABLE" matches "variable"
 * - "CLASS_METHOD" matches "class method", "ClassMethod", "class-method"
 * - "identifier" matches "IDENTIFIER", "Identifier"
 */
private fun equalsAlphaIgnoreCase(a: CharSequence, b: CharSequence): Boolean {
    var i = 0
    var j = 0
    val na = a.length
    val nb = b.length

    while (true) {
        while (i < na && !a[i].isAsciiLetter()) i++
        while (j < nb && !b[j].isAsciiLetter()) j++

        if (i >= na && j >= nb) return true
        if (i >= na || j >= nb) return false
        if (a[i].lowerAscii() != b[j].lowerAscii()) return false

        i++
        j++
    }
}

private fun Char.isAsciiLetter(): Boolean =
    (this in 'A'..'Z') || (this in 'a'..'z')

private fun Char.lowerAscii(): Char =
    if (this in 'A'..'Z') (this + 32) else this

fun ASTNode.isVariable() = equalsAlphaIgnoreCase(this.elementType.toString(), VARIABLE)
fun ASTNode.isClass() = equalsAlphaIgnoreCase(this.elementType.toString(), CLASS)
fun ASTNode.isClassMethod() = equalsAlphaIgnoreCase(this.elementType.toString(), CLASS_METHOD)
fun ASTNode.isIdentifier() = equalsAlphaIgnoreCase(this.elementType.toString(), IDENTIFIER)
fun ASTNode.isMethodReference() = this.elementType == PhpElementTypes.METHOD_REFERENCE
fun ASTNode.isParameterList() = this.elementType == PhpElementTypes.PARAMETER_LIST
fun ASTNode.isAssignmentExpression() = this.elementType == PhpElementTypes.ASSIGNMENT_EXPRESSION
fun ASTNode.isFieldReference() = this.elementType == PhpElementTypes.FIELD_REFERENCE
fun ASTNode.isString() = this.elementType == PhpElementTypes.STRING
fun ASTNode.isHeredoc() = this.elementType == PhpElementTypes.HEREDOC
fun ASTNode.isArrayCreationExpression() = this.elementType == PhpElementTypes.ARRAY_CREATION_EXPRESSION
fun ASTNode.isFunctionCall() = this.elementType == PhpElementTypes.FUNCTION_CALL
fun ASTNode.isModifierList() = this.elementType == PhpElementTypes.MODIFIER_LIST
fun ASTNode.isArrayAccessExpression() = this.elementType == PhpElementTypes.ARRAY_ACCESS_EXPRESSION
fun ASTNode.isHashArrayElement() = this.elementType == PhpElementTypes.HASH_ARRAY_ELEMENT
fun ASTNode.isArrayKey() = this.elementType == PhpElementTypes.ARRAY_KEY
fun ASTNode.isArrayValue() = this.elementType == PhpElementTypes.ARRAY_VALUE
fun ASTNode.isTernaryExpression() = this.elementType == PhpElementTypes.TERNARY_EXPRESSION
fun ASTNode.isMatchExpression() = this.elementType == PhpElementTypes.MATCH_EXPRESSION
fun ASTNode.isMatchArm() = this.elementType == PhpElementTypes.MATCH_ARM
fun ASTNode.isParenthesizedExpression() = this.elementType == PhpElementTypes.PARENTHESIZED_EXPRESSION
fun ASTNode.isDefaultMatchArm() = this.elementType == PhpElementTypes.DEFAULT_MATCH_ARM
fun ASTNode.isFunction() = equalsAlphaIgnoreCase(this.elementType.toString(), FUNCTION)
fun ASTNode.isClosure() = this.elementType == PhpElementTypes.CLOSURE

/**
 * A node that introduces a new local variable scope: a method, a function, or a closure.
 * Arrow functions (`fn() => ...`) count as a scope too, even though PHP captures the
 * enclosing scope by value. This is a known simplification.
 */
fun ASTNode.isScopeNode() = this.isClassMethod() || this.isFunction() || this.isClosure()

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
    var child = firstChildNode
    while (child != null) {
        if (child.elementType != TokenType.WHITE_SPACE &&
            child.elementType != PhpTokenTypes.opCOMMA &&
            child.psi !is PsiComment
        ) {
            result.add(child)
        }
        child = child.treeNext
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
    var child = firstChildNode
    while (child != null) {
        when {
            child.isVariable() -> receiverName = child.text.removePrefix("$")
            child.elementType == PhpTokenTypes.IDENTIFIER -> methodName = child.text
            child.isParameterList() -> parameters = child.parameterNodes()
        }
        child = child.treeNext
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
    var child = node.firstChildNode
    while (child != null) {
        collectMethodCallsInto(child, result, predicate)
        child = child.treeNext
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
    var child = node.firstChildNode
    while (child != null) {
        collectMethodDeclarationsInto(child, result)
        child = child.treeNext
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

    var child = firstChildNode
    while (child != null) {
        when {
            child.isModifierList() -> {
                var modifier = child.firstChildNode
                while (modifier != null) {
                    when (modifier.elementType) {
                        PhpTokenTypes.kwPUBLIC -> isPublic = true
                        PhpTokenTypes.kwPRIVATE,
                        PhpTokenTypes.kwPROTECTED -> isPublic = false
                    }
                    modifier = modifier.treeNext
                }
            }
            child.elementType == PhpTokenTypes.IDENTIFIER -> methodName = child.text
        }
        child = child.treeNext
    }

    return methodName?.let { MethodDeclaration(node = this, name = it, isPublic = isPublic) }
}

/**
 * The unquoted value of a STRING node, or of a wrapper node (such as ARRAY_KEY or ARRAY_VALUE)
 * whose direct child is a STRING. Null for anything else, so a variable such as `$key` is never
 * mistaken for a literal.
 */
fun ASTNode.stringLiteralValue(): String? {
    if (isString()) {
        return plainStringValue()
    }
    var child = firstChildNode
    while (child != null) {
        if (child.isString()) {
            return child.plainStringValue()
        }
        child = child.treeNext
    }
    return null
}

/**
 * Whether this is a STRING node with an embedded variable or `{...}` expression, whose value
 * is built at runtime.
 */
fun ASTNode.isInterpolatedString(): Boolean =
    (isString() || isHeredoc()) && getChildren(null).any { it.firstChildNode != null }

/**
 * The text of a STRING node between its quotes, or of a HEREDOC node between its start and end,
 * with escape sequences as written. Null for an interpolated string and for any other node.
 */
fun ASTNode.plainStringValue(): String? {
    if (!(isString() || isHeredoc()) || isInterpolatedString()) {
        return null
    }
    val text = text
    return when {
        text.startsWith("<<<") -> {
            val children = getChildren(null)
            if (children.size < 2) {
                null
            } else {
                children.slice(1 until children.size - 1).joinToString("") { it.text }
            }
        }
        text.length >= 2 && (text[0] == '\'' || text[0] == '"') && text.last() == text[0] ->
            text.substring(1, text.length - 1)
        else -> null
    }
}

/**
 * A piece of a string that is joined from several: of an interpolated string as written between
 * its quotes, or of a concatenation.
 */
sealed class StringPart {

    /**
     * Text of the string, with escape sequences as written.
     */
    data class Text(val text: String) : StringPart()

    /**
     * An embedded variable or `{...}` expression, or an operand of a concatenation, whose value
     * is built at runtime.
     */
    data class Hole(val node: ASTNode) : StringPart() {

        /**
         * The name of the variable, when the hole is a plain variable rather than another
         * expression.
         */
        val variableName: String?
            get() = node.plainVariableName()
    }
}

/**
 * The name of a VARIABLE node without its `$`, when it is a plain variable rather than one
 * holding another expression. Null for any other node.
 */
fun ASTNode.plainVariableName(): String? {
    val children = getChildren(null)
    if (!isVariable() || children.any { it.firstChildNode != null }) {
        return null
    }
    return children.firstOrNull { it.isVariable() }?.text?.removePrefix("$")
}

/**
 * The parts of a STRING or HEREDOC node in order, or null for any other node. A string with no
 * interpolation is one text part, or none when it is empty.
 */
fun ASTNode.stringParts(): List<StringPart>? {
    if (!(isString() || isHeredoc())) {
        return null
    }
    val text = text
    if (isString() && !(text.length >= 2 && (text[0] == '\'' || text[0] == '"') && text.last() == text[0])) {
        return null
    }
    val children = getChildren(null)
    if (children.size < 2) {
        return null
    }
    val parts = mutableListOf<StringPart>()
    val pending = StringBuilder()
    for (child in children.slice(1 until children.size - 1)) {
        if (child.firstChildNode == null) {
            pending.append(child.text)
            continue
        }
        if (pending.isNotEmpty()) {
            parts += StringPart.Text(pending.toString())
            pending.setLength(0)
        }
        parts += StringPart.Hole(child)
    }
    if (pending.isNotEmpty()) {
        parts += StringPart.Text(pending.toString())
    }
    return parts
}

/**
 * The parts a string built at runtime is joined from, in order: those of an interpolated STRING
 * or HEREDOC node, or the operands of a concatenation, each as a hole. Null for any other node,
 * for a string with a hole that is not a plain variable, and when a variable is in it twice,
 * at any depth, since its values cannot be chosen apart.
 */
fun ASTNode.joinedParts(): List<StringPart>? {
    val parts = when {
        isConcatenation() -> concatenationOperands().map { StringPart.Hole(it) }
        isInterpolatedString() ->
            stringParts()?.takeIf { parts -> parts.all { it !is StringPart.Hole || it.variableName != null } }
        else -> null
    } ?: return null
    val variables = plainVariableNames()
    return if (variables.distinct().size == variables.size) parts else null
}

// The name of each plain variable at or below this node:
private fun ASTNode.plainVariableNames(): List<String> {
    val name = plainVariableName()
    return if (name != null) listOf(name) else getChildren(null).flatMap { it.plainVariableNames() }
}

fun ASTNode.isConcatenation() = this.elementType == PhpElementTypes.CONCATENATION_EXPRESSION

/**
 * The operands of a concatenation in order, with those of a concatenation nested in it in its
 * place.
 */
fun ASTNode.concatenationOperands(): List<ASTNode> {
    val result = mutableListOf<ASTNode>()
    var child = firstChildNode
    while (child != null) {
        when {
            child.isConcatenation() -> result += child.concatenationOperands()
            child.firstChildNode != null && child.psi !is PsiComment -> result += child
        }
        child = child.treeNext
    }
    return result
}

/**
 * The contents of a string literal with no interpolation, or null.
 */
fun StringLiteralExpression.plainContents(): String? =
    if (node.isInterpolatedString()) null else contents

/**
 * True for a `compact(...)` function call (name compared ignoring case, leading backslash allowed).
 */
fun ASTNode.isCompactCall(): Boolean {
    if (!isFunctionCall()) {
        return false
    }
    var child = firstChildNode
    while (child != null) {
        if (child.isParameterList()) {
            return false
        }
        if (child.text.trim().removePrefix("\\").equals("compact", ignoreCase = true)) {
            return true
        }
        child = child.treeNext
    }
    return false
}

/**
 * The string key of a `'key' => value` hash element, or null when the key is not a literal.
 */
internal fun hashElementKey(hashElement: ASTNode): String? =
    firstChildWhere(hashElement) { it.isArrayKey() }?.stringLiteralValue()

/**
 * The value expression node of a `'key' => value` hash element.
 */
internal fun hashElementValueNode(hashElement: ASTNode): ASTNode? =
    firstChildWhere(hashElement) { it.isArrayValue() }?.firstChildNode

internal fun firstChildWhere(node: ASTNode, predicate: (ASTNode) -> Boolean): ASTNode? {
    var child = node.firstChildNode
    while (child != null) {
        if (predicate(child)) {
            return child
        }
        child = child.treeNext
    }
    return null
}
