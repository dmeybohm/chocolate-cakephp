package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.cake.isCalledOnViewBuilder
import com.daveme.chocolateCakePHP.StringPart
import com.daveme.chocolateCakePHP.cake.templateNameLiterals
import com.daveme.chocolateCakePHP.concatenationOperands
import com.daveme.chocolateCakePHP.isConcatenation
import com.daveme.chocolateCakePHP.isInterpolatedString
import com.daveme.chocolateCakePHP.stringParts
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.AssignmentExpression
import com.jetbrains.php.lang.psi.elements.ForeachStatement
import com.jetbrains.php.lang.psi.elements.Function
import com.jetbrains.php.lang.psi.elements.Global
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.MultiassignmentExpression
import com.jetbrains.php.lang.psi.elements.ParameterList
import com.jetbrains.php.lang.psi.elements.ParenthesizedExpression
import com.jetbrains.php.lang.psi.elements.PhpLoop
import com.jetbrains.php.lang.psi.elements.PhpMatchExpression
import com.jetbrains.php.lang.psi.elements.PhpStaticStatement
import com.jetbrains.php.lang.psi.elements.PhpUnset
import com.jetbrains.php.lang.psi.elements.SelfAssignmentExpression
import com.jetbrains.php.lang.psi.elements.Statement
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression
import com.jetbrains.php.lang.psi.elements.TernaryExpression
import com.jetbrains.php.lang.psi.elements.Variable

/**
 * Whether every value [expression] can have is known: it is built of plain string literals, through
 * ternaries, `match` arms, parentheses, interpolation, concatenation and local variables whose
 * [knownAssignments] are.
 */
fun isKnownValue(expression: PsiElement?): Boolean = knownLiterals(expression) != null

/**
 * The string literals and concatenations giving every value [expression] can have, or null when
 * a value is not known. A literal of an assignment reaching a variable in [expression] is
 * included, and so are the literals an interpolated literal or a concatenation is built from.
 */
fun knownLiterals(expression: PsiElement?): List<PsiElement>? =
    knownLiterals(expression, HashSet())

private fun knownLiterals(expression: PsiElement?, visited: MutableSet<AssignmentExpression>): List<PsiElement>? {
    return when (expression) {
        is StringLiteralExpression ->
            if (expression.node.isInterpolatedString()) knownInterpolatedLiterals(expression, visited)
            else listOf(expression)
        is TernaryExpression ->
            if (expression.isShort) null
            else knownLiterals(expression.trueVariant, visited)?.let { trueLiterals ->
                knownLiterals(expression.falseVariant, visited)?.let { trueLiterals + it }
            }
        is PhpMatchExpression -> (expression.matchArms + listOfNotNull(expression.defaultMatchArm)).distinct()
            .map { knownLiterals(it.bodyExpression, visited) ?: return null }
            .flatten()
        is ParenthesizedExpression -> knownLiterals(expression.argument, visited)
        is Variable -> {
            val assignments = knownAssignments(expression) ?: return null
            assignments.flatMap { assignment ->
                if (!visited.add(assignment)) {
                    return null
                }
                val literals = knownLiterals(assignment.value, visited)
                visited.remove(assignment)
                literals ?: return null
            }
        }
        else ->
            if (expression?.node?.isConcatenation() == true) knownConcatenationLiterals(expression, visited)
            else null
    }
}

// Known when each hole is a plain variable that is, and the literal gives a name:
private fun knownInterpolatedLiterals(
    literal: StringLiteralExpression,
    visited: MutableSet<AssignmentExpression>,
): List<PsiElement>? {
    val holeLiterals = literal.node.stringParts().orEmpty().flatMap { part ->
        when (part) {
            is StringPart.Text -> emptyList()
            is StringPart.Hole -> {
                if (part.variableName == null) {
                    return null
                }
                knownLiterals(part.node.psi as? Variable ?: return null, visited) ?: return null
            }
        }
    }
    return if (templateNameLiterals(literal).isEmpty()) null else listOf(literal) + holeLiterals
}

private fun knownConcatenationLiterals(
    concatenation: PsiElement,
    visited: MutableSet<AssignmentExpression>,
): List<PsiElement>? {
    val operandLiterals = concatenation.node.concatenationOperands().flatMap { operand ->
        knownLiterals(operand.psi, visited) ?: return null
    }
    return if (templateNameLiterals(concatenation).isEmpty()) null else listOf(concatenation) + operandLiterals
}

/**
 * The plain assignments to the local variable [variable] whose value can be its value where it is
 * used, or null when its value is not known that way.
 *
 * Not known: `$this`, a parameter, a variable written other than by a plain assignment in its
 * scope (a compound assignment, a reference, `foreach`, `list()`, `global`, `static`, `unset()`
 * or being passed before the use to a call other than one of the view methods that take a
 * template name), one assigned again later in a loop around the use,
 * or one no assignment reaches. An assignment that a later one replaces on the way to the use,
 * in a block that holds the use, does not reach it.
 */
fun knownAssignments(variable: Variable): List<AssignmentExpression>? {
    val name = variable.name ?: return null
    if (name == "this") {
        return null
    }
    val function = PsiTreeUtil.getParentOfType(variable, Function::class.java)
    val scope: PsiElement = function ?: variable.containingFile ?: return null
    if (function != null && function.parameters.any { it.name == name }) {
        return null
    }
    if (scope.text.contains("&\$$name")) {
        return null
    }
    val useOffset = variable.textRange.startOffset
    val occurrences = PsiTreeUtil.findChildrenOfType(scope, Variable::class.java).filter {
        it != variable && it.name == name && PsiTreeUtil.getParentOfType(it, Function::class.java) == function
    }
    val assignments = mutableListOf<AssignmentExpression>()
    for (occurrence in occurrences) {
        val isBefore = occurrence.textRange.startOffset < useOffset
        val parent = occurrence.parent
        if (parent is AssignmentExpression && parent !is SelfAssignmentExpression && parent.variable == occurrence) {
            when {
                isBefore -> assignments += parent
                isInLoopAround(occurrence, variable, scope) -> return null
            }
            continue
        }
        if (isOtherWrite(occurrence) || (isBefore && parent is ParameterList && !takesNamesByValue(parent.parent))) {
            return null
        }
    }
    val reaching = assignments.filter { earlier ->
        assignments.none { later -> later.textRange.startOffset > earlier.textRange.startOffset && replacesOnTheWay(later, variable) }
    }
    return reaching.ifEmpty { null }
}

// The framework's view methods that take a template name, which take it by value:
private fun takesNamesByValue(call: PsiElement?): Boolean {
    val reference = call as? MethodReference ?: return false
    return reference.name?.lowercase() in VIEW_NAME_METHODS && (reference.classReference as? Variable)?.name == "this" ||
        reference.name in BUILDER_NAME_METHODS && isCalledOnViewBuilder(reference)
}

private val VIEW_NAME_METHODS = setOf("element", "render")

private val BUILDER_NAME_METHODS = setOf("setTemplate", "setTemplatePath")

private fun isOtherWrite(occurrence: Variable): Boolean {
    val parent = occurrence.parent
    if (parent is SelfAssignmentExpression && parent.variable == occurrence) {
        return true
    }
    if (parent is PhpUnset || parent is Global || parent is PhpStaticStatement ||
        PsiTreeUtil.getParentOfType(occurrence, Global::class.java, PhpStaticStatement::class.java) != null
    ) {
        return true
    }
    val foreach = PsiTreeUtil.getParentOfType(occurrence, ForeachStatement::class.java)
    if (foreach != null && foreach.variables.any { PsiTreeUtil.isAncestor(it, occurrence, false) }) {
        return true
    }
    val multi = PsiTreeUtil.getParentOfType(occurrence, MultiassignmentExpression::class.java)
    if (multi != null && multi.variables.any { PsiTreeUtil.isAncestor(it, occurrence, false) }) {
        return true
    }
    // An array destructuring target, `[$a, $b] = ...`:
    val assignment = PsiTreeUtil.getParentOfType(occurrence, AssignmentExpression::class.java)
    val target = assignment?.variable
    return target != null && target != occurrence && PsiTreeUtil.isAncestor(target, occurrence, false)
}

// A statement of a block that holds the use runs on every way to it:
private fun replacesOnTheWay(assignment: AssignmentExpression, use: PsiElement): Boolean {
    val statement = assignment.parent as? Statement ?: return false
    val block = statement.parent ?: return false
    return PsiTreeUtil.isAncestor(block, use, true)
}

private fun isInLoopAround(write: PsiElement, use: PsiElement, scope: PsiElement): Boolean {
    var loop = PsiTreeUtil.getParentOfType(use, PhpLoop::class.java)
    while (loop != null && PsiTreeUtil.isAncestor(scope, loop, true)) {
        if (PsiTreeUtil.isAncestor(loop, write, true)) {
            return true
        }
        loop = PsiTreeUtil.getParentOfType(loop, PhpLoop::class.java)
    }
    return false
}
