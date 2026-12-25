package com.daveme.chocolateCakePHP.core

import com.intellij.lang.ASTNode
import com.jetbrains.php.lang.parser.PhpElementTypes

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
fun ASTNode.isArrayAccessExpression() = this.elementType == PhpElementTypes.ARRAY_ACCESS_EXPRESSION
fun ASTNode.isHashArrayElement() = this.elementType == PhpElementTypes.HASH_ARRAY_ELEMENT
fun ASTNode.isArrayKey() = this.elementType == PhpElementTypes.ARRAY_KEY
fun ASTNode.isArrayValue() = this.elementType == PhpElementTypes.ARRAY_VALUE
fun ASTNode.isTernaryExpression() = this.elementType == PhpElementTypes.TERNARY_EXPRESSION
fun ASTNode.isMatchExpression() = this.elementType == PhpElementTypes.MATCH_EXPRESSION
fun ASTNode.isMatchArm() = this.elementType == PhpElementTypes.MATCH_ARM
fun ASTNode.isParenthesizedExpression() = this.elementType == PhpElementTypes.PARENTHESIZED_EXPRESSION
fun ASTNode.isDefaultMatchArm() = this.elementType == PhpElementTypes.DEFAULT_MATCH_ARM
private fun ASTNode.isFunction() = equalsAlphaIgnoreCase(this.elementType.toString(), FUNCTION)
private fun ASTNode.isClosure() = this.elementType == PhpElementTypes.CLOSURE

/**
 * A node that introduces a new local variable scope: a method, a function, or a closure.
 * Arrow functions (`fn() => ...`) count as a scope too, even though PHP captures the
 * enclosing scope by value. This is a known simplification.
 */
fun ASTNode.isScopeNode() = this.isClassMethod() || this.isFunction() || this.isClosure()

/**
 * Calls [action] on each direct child of this node, in order, without making a list of them.
 */
inline fun ASTNode.forEachChild(action: (ASTNode) -> Unit) {
    var child = firstChildNode
    while (child != null) {
        action(child)
        child = child.treeNext
    }
}

/**
 * The first direct child of this node that [predicate] accepts.
 */
inline fun ASTNode.firstChildOrNull(predicate: (ASTNode) -> Boolean): ASTNode? {
    forEachChild { if (predicate(it)) return it }
    return null
}

/**
 * The string key of a `'key' => value` hash element, or null when the key is not a literal.
 */
internal fun hashElementKey(hashElement: ASTNode): String? =
    hashElement.firstChildOrNull { it.isArrayKey() }?.stringLiteralValue()

/**
 * The value expression node of a `'key' => value` hash element.
 */
internal fun hashElementValueNode(hashElement: ASTNode): ASTNode? =
    hashElement.firstChildOrNull { it.isArrayValue() }?.firstChildNode
