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

fun ASTNode.isVariable() = equalsAlphaIgnoreCase(elementType.toString(), VARIABLE)
fun ASTNode.isClass() = equalsAlphaIgnoreCase(elementType.toString(), CLASS)
fun ASTNode.isClassMethod() = equalsAlphaIgnoreCase(elementType.toString(), CLASS_METHOD)
fun ASTNode.isIdentifier() = equalsAlphaIgnoreCase(elementType.toString(), IDENTIFIER)
fun ASTNode.isMethodReference() = elementType == PhpElementTypes.METHOD_REFERENCE
fun ASTNode.isParameterList() = elementType == PhpElementTypes.PARAMETER_LIST
fun ASTNode.isAssignmentExpression() = elementType == PhpElementTypes.ASSIGNMENT_EXPRESSION
fun ASTNode.isFieldReference() = elementType == PhpElementTypes.FIELD_REFERENCE
fun ASTNode.isString() = elementType == PhpElementTypes.STRING
fun ASTNode.isHeredoc() = elementType == PhpElementTypes.HEREDOC
fun ASTNode.isArrayCreationExpression() = elementType == PhpElementTypes.ARRAY_CREATION_EXPRESSION
fun ASTNode.isFunctionCall() = elementType == PhpElementTypes.FUNCTION_CALL
fun ASTNode.isArrayAccessExpression() = elementType == PhpElementTypes.ARRAY_ACCESS_EXPRESSION
fun ASTNode.isHashArrayElement() = elementType == PhpElementTypes.HASH_ARRAY_ELEMENT
fun ASTNode.isArrayKey() = elementType == PhpElementTypes.ARRAY_KEY
fun ASTNode.isArrayValue() = elementType == PhpElementTypes.ARRAY_VALUE
fun ASTNode.isTernaryExpression() = elementType == PhpElementTypes.TERNARY_EXPRESSION
fun ASTNode.isMatchExpression() = elementType == PhpElementTypes.MATCH_EXPRESSION
fun ASTNode.isMatchArm() = elementType == PhpElementTypes.MATCH_ARM
fun ASTNode.isParenthesizedExpression() = elementType == PhpElementTypes.PARENTHESIZED_EXPRESSION
fun ASTNode.isDefaultMatchArm() = elementType == PhpElementTypes.DEFAULT_MATCH_ARM
private fun ASTNode.isFunction() = equalsAlphaIgnoreCase(elementType.toString(), FUNCTION)
private fun ASTNode.isClosure() = elementType == PhpElementTypes.CLOSURE

/**
 * A node that introduces a new local variable scope: a method, a function, or a closure.
 * Arrow functions (`fn() => ...`) count as a scope too, even though PHP captures the
 * enclosing scope by value. This is a known simplification.
 */
fun ASTNode.isScopeNode() = isClassMethod() || isFunction() || isClosure()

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
