package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.core.ScopeAssignments
import com.daveme.chocolateCakePHP.core.StringPart
import com.daveme.chocolateCakePHP.core.assignedValueNodes
import com.daveme.chocolateCakePHP.core.isConcatenation
import com.daveme.chocolateCakePHP.core.isDefaultMatchArm
import com.daveme.chocolateCakePHP.core.isExpressionNode
import com.daveme.chocolateCakePHP.core.isHeredoc
import com.daveme.chocolateCakePHP.core.isMatchArm
import com.daveme.chocolateCakePHP.core.isMatchExpression
import com.daveme.chocolateCakePHP.core.isParenthesizedExpression
import com.daveme.chocolateCakePHP.core.isString
import com.daveme.chocolateCakePHP.core.isTernaryExpression
import com.daveme.chocolateCakePHP.core.isVariable
import com.daveme.chocolateCakePHP.core.joinedParts
import com.daveme.chocolateCakePHP.core.plainStringValue
import com.intellij.lang.ASTNode
import com.intellij.psi.PsiElement
import com.jetbrains.php.lang.lexer.PhpTokenTypes
import com.jetbrains.php.lang.psi.elements.ParenthesizedExpression
import com.jetbrains.php.lang.psi.elements.PhpMatchArm
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression
import com.jetbrains.php.lang.psi.elements.TernaryExpression

/**
 * Every name a template expression can evaluate to, by the rules of [templateNameNodes], each
 * once.
 */
fun templateNamesOfExpression(expression: PsiElement?): List<String> =
    expression?.node?.let { extractTemplateNames(it, ScopeAssignments()) }.orEmpty()

/**
 * A template name, given by the string literal or concatenation that spells it.
 */
data class TemplateNameLiteral(
    /**
     * A string literal, or a concatenation building the name.
     */
    val literal: PsiElement,
    /**
     * Whether the literal was reached through a variable rather than in the expression itself.
     */
    val throughVariable: Boolean,
    /**
     * The name, which for an interpolated literal or a concatenation is one of the names it
     * expands to.
     */
    val name: String,
    /**
     * The literals the parts of an interpolated literal or a concatenation took their values from.
     */
    val holeLiterals: List<PsiElement> = emptyList(),
)

/**
 * Every string literal a template expression can evaluate to, by the rules of
 * [templateNameNodes], in source order of the expression and including repeats.
 */
fun templateNameLiterals(expression: PsiElement?): List<TemplateNameLiteral> {
    val node = expression?.node ?: return emptyList()
    return templateNameNodes(node, ScopeAssignments()).map { name ->
        TemplateNameLiteral(name.node.psi, name.throughVariable, name.name, name.holeNodes.map { it.psi })
    }
}

/**
 * The outermost expression [element] is a value of or is joined into, through ternary
 * branches, match arm bodies, parentheses and concatenations: the whole template argument when
 * [element] is part of one.
 *
 * Null when [element] is in a position that is never a template name, such as the condition
 * of a full ternary or of a match arm.
 */
fun templateArgumentOfLiteral(element: PsiElement): PsiElement? {
    var current = element
    while (true) {
        val parent = current.parent ?: return null
        current = when (parent) {
            is TernaryExpression -> {
                // The condition of a short ternary is also its value:
                if (parent.condition == current && !parent.isShort) return null
                parent
            }
            is ParenthesizedExpression -> parent
            is PhpMatchArm -> {
                if (parent.bodyExpression != current) return null
                // The arm's parent is the match expression itself
                parent.parent ?: return null
            }
            else -> if (parent.node.isConcatenation()) parent else return current
        }
    }
}

/**
 * The template names a click on [stringLiteral] in the template argument [argument] goes to:
 * those of the branch it spells, or that are built from it.
 */
fun templateNamesOfClickedLiteral(stringLiteral: StringLiteralExpression, argument: PsiElement): List<String> =
    templateNameLiterals(argument)
        .filter { it.literal == stringLiteral || stringLiteral in it.holeLiterals }
        .map { it.name }
        .distinct()

/**
 * Whether [stringLiteral] is an operand of a concatenation within the template argument
 * [argument], rather than a whole branch of it.
 */
fun isInConcatenation(stringLiteral: StringLiteralExpression, argument: PsiElement): Boolean =
    generateSequence(stringLiteral.parent) { it.parent }
        .takeWhile { it != argument.parent }
        .any { it.node.isConcatenation() }

/**
 * Every name a template expression can evaluate to, by the rules of [templateNameNodes], each
 * once.
 */
internal fun extractTemplateNames(node: ASTNode, scopeAssignments: ScopeAssignments): List<String> =
    templateNameNodes(node, scopeAssignments).map { it.name }.distinct()

/**
 * A template name, given by the node of the string or concatenation that spells it.
 */
private data class TemplateNameNode(
    /**
     * A string, or a concatenation building the name.
     */
    val node: ASTNode,
    /**
     * Whether the node was reached through a variable rather than in the expression itself.
     */
    val throughVariable: Boolean,
    /**
     * The name, which for an interpolated string or a concatenation is one of the names it
     * expands to.
     */
    val name: String,
    /**
     * The nodes the parts of an interpolated string or a concatenation took their values from.
     */
    val holeNodes: List<ASTNode> = emptyList(),
)

/**
 * Every name a template expression can evaluate to, each with the node that spells it, in
 * source order of the expression and including repeats.
 *
 * Handles:
 *   'literal'                               -> ["literal"]
 *   "x_$y", 'x_' . $y                       -> "x_" followed by each value of $y, when $y is a
 *                                              variable with values, and up to MAX_EXPANDED_TEMPLATE_NAMES
 *   $cond ? 'a' : 'b'                       -> ["a", "b"]   (the condition is never inspected)
 *   $cond ?: 'b'                            -> the values of $cond, which it gives when truthy,
 *                                              then ["b"]
 *   match ($x) { 1 => 'a', default => 'b' } -> ["a", "b"]  (arm conditions are never inspected)
 *   ('a')                                   -> ["a"]
 *   $var                                    -> the values of every `$var = <expr>` that precedes
 *                                              the use in the same scope (see assignedValueNodes)
 * These nest, so a ternary inside a match arm works too, and a variable may be assigned a
 * ternary of other variables. Anything else yields no values.
 *
 * The walk reads the AST and touches neither PSI nor the project, so the indexes run it as
 * well as the gutter markers, and they always agree.
 */
private fun templateNameNodes(node: ASTNode, scopeAssignments: ScopeAssignments): List<TemplateNameNode> =
    templateNameNodes(node, scopeAssignments, HashSet(), throughVariable = false)

// [visited] holds the assigned values already expanded on the current path, and stops cycles
// such as `$a = $b; $b = $a;` or `$a = $a ?: 'x'`.
private fun templateNameNodes(
    node: ASTNode,
    scopeAssignments: ScopeAssignments,
    visited: MutableSet<ASTNode>,
    throughVariable: Boolean,
): List<TemplateNameNode> {
    fun namesOf(nodes: List<ASTNode>) =
        nodes.flatMap { templateNameNodes(it, scopeAssignments, visited, throughVariable) }
    return when {
        node.isString() || node.isHeredoc() || node.isConcatenation() -> {
            val plain = node.plainStringValue()
            if (plain != null) {
                listOf(TemplateNameNode(node, throughVariable, plain))
            } else {
                expandedNames(node, scopeAssignments, visited, throughVariable)
            }
        }
        node.isVariable() -> assignedValueNodes(node, scopeAssignments).flatMap { value ->
            if (!visited.add(value)) {
                return@flatMap emptyList()
            }
            val names = templateNameNodes(value, scopeAssignments, visited, throughVariable = true)
            visited.remove(value)
            names
        }
        node.isTernaryExpression() -> namesOf(ternaryValues(node))
        node.isMatchExpression() ->
            namesOf(
                node.getChildren(null)
                    .filter { it.isMatchArm() || it.isDefaultMatchArm() }
                    .flatMap { matchArmBody(it) },
            )
        node.isParenthesizedExpression() -> namesOf(node.getChildren(null).filter { isExpressionNode(it) })
        else -> emptyList()
    }
}

// A value of one part of a joined name, and the nodes it came from:
private class PartValue(val text: String, val nodes: List<ASTNode>)

// A name for each combination of the values of the parts [joined], an interpolated string or
// a concatenation, is joined from:
private fun expandedNames(
    joined: ASTNode,
    scopeAssignments: ScopeAssignments,
    visited: MutableSet<ASTNode>,
    throughVariable: Boolean,
): List<TemplateNameNode> {
    val parts = joined.joinedParts() ?: return emptyList()
    val partValues = parts.map { part ->
        when (part) {
            is StringPart.Text -> listOf(PartValue(part.text, emptyList()))
            is StringPart.Hole ->
                templateNameNodes(part.node, scopeAssignments, visited, throughVariable)
                    .map { PartValue(it.name, listOf(it.node) + it.holeNodes) }
        }
    }
    return expandTemplateNames(partValues) { it.text }.map { expanded ->
        TemplateNameNode(joined, throughVariable, expanded.name, expanded.values.flatMap { it.nodes })
    }
}

// The expressions a ternary can evaluate to: its branches, and for a short ternary its
// condition, which it gives when that is truthy.
private fun ternaryValues(ternary: ASTNode): List<ASTNode> {
    val condition = mutableListOf<ASTNode>()
    val branches = mutableListOf<ASTNode>()
    var afterQuestion = false
    for (child in ternary.getChildren(null)) {
        when {
            child.elementType == PhpTokenTypes.opQUEST -> afterQuestion = true
            !isExpressionNode(child) -> continue
            afterQuestion -> branches += child
            else -> condition += child
        }
    }
    return if (branches.size == 1) condition + branches else branches
}

// The expression after the `=>` of a match arm, whose conditions come before it:
private fun matchArmBody(arm: ASTNode): List<ASTNode> =
    arm.getChildren(null)
        .dropWhile { it.elementType != PhpTokenTypes.opHASH_ARRAY }
        .filter { isExpressionNode(it) }
