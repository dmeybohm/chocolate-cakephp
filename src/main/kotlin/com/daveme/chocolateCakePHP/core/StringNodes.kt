package com.daveme.chocolateCakePHP.core

import com.intellij.lang.ASTNode
import com.intellij.psi.PsiComment
import com.jetbrains.php.lang.parser.PhpElementTypes
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

/**
 * The unquoted value of a STRING node, or of a wrapper node (such as ARRAY_KEY or ARRAY_VALUE)
 * whose direct child is a STRING. Null for anything else, so a variable such as `$key` is never
 * mistaken for a literal.
 */
fun ASTNode.stringLiteralValue(): String? {
    if (isString()) {
        return plainStringValue()
    }
    return firstChildOrNull { it.isString() }?.plainStringValue()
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
    forEachChild { child ->
        when {
            child.isConcatenation() -> result += child.concatenationOperands()
            child.firstChildNode != null && child.psi !is PsiComment -> result += child
        }
    }
    return result
}

/**
 * The contents of a string literal with no interpolation, or null.
 */
fun StringLiteralExpression.plainContents(): String? =
    if (node.isInterpolatedString()) null else contents
