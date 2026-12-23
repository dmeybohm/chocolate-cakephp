package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.php.StringPart
import com.daveme.chocolateCakePHP.php.isConcatenation
import com.daveme.chocolateCakePHP.php.isInterpolatedString
import com.daveme.chocolateCakePHP.php.joinedParts
import com.daveme.chocolateCakePHP.pluginPrefixOf
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.AssignmentExpression
import com.jetbrains.php.lang.psi.elements.Function
import com.jetbrains.php.lang.psi.elements.ParenthesizedExpression
import com.jetbrains.php.lang.psi.elements.PhpMatchArm
import com.jetbrains.php.lang.psi.elements.PhpMatchExpression
import com.jetbrains.php.lang.psi.elements.SelfAssignmentExpression
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression
import com.jetbrains.php.lang.psi.elements.TernaryExpression
import com.jetbrains.php.lang.psi.elements.Variable

fun addViewFilenameExtension(
    templatesDirectory: TemplatesDir,
    name: String,
    settings: Settings,
    convertCase: Boolean
): String {
    return when (templatesDirectory) {
        is CakeFourAndLaterTemplatesDir ->
            "${name.conditionalCamelCaseToUnderscore(convertCase)}.php" // cake 4+
        is CakeThreeTemplatesDir ->
            "${name.conditionalCamelCaseToUnderscore(convertCase)}.${settings.cakeTemplateExtension}"
        is CakeTwoTemplatesDir ->
            "${name.conditionalCamelCaseToUnderscore(convertCase)}.${settings.cakeTwoTemplateExtension}"
    }

}

/**
 * The template name CakePHP looks up for a name given in code. The part after a plugin prefix
 * is underscored when it has no slash and used as written otherwise. A dotted prefix that names
 * no configured plugin is part of the name.
 */
fun renderedTemplateName(name: String, settings: Settings): String {
    val prefix = settings.pluginPrefixOf(name) ?: return inflectedTemplateName(name)
    return name.substring(0, name.length - prefix.rest.length) + inflectedTemplateName(prefix.rest)
}

/**
 * The template name CakePHP looks up for a name without a plugin prefix: underscored when it
 * has no slash, and as written otherwise.
 */
fun inflectedTemplateName(name: String): String =
    if (name.contains('/')) name else name.camelCaseToUnderscore()

/**
 * Collect every literal string a template expression can evaluate to.
 *
 * Handles:
 *   'literal'                               -> ["literal"]
 *   $cond ? 'a' : 'b'                       -> ["a", "b"]   (the condition is never inspected)
 *   $cond ?: 'b'                            -> ["b"]
 *   match ($x) { 1 => 'a', default => 'b' } -> ["a", "b"]  (arm conditions are never inspected)
 *   ('a')                                   -> ["a"]
 *   $var                                    -> the values of every `$var = <expr>` that precedes
 *                                              the use in the same scope (see templateNameLiteralsOfVariable)
 * These nest, so a ternary inside a match arm works too, and a variable may be assigned a
 * ternary of other variables. Anything else yields no values.
 *
 * This mirrors the AST-level rules in ViewFileDataIndexer so the gutter markers and the
 * view file index always agree.
 */
fun templateNamesFromExpression(expression: PsiElement?): List<String> {
    // Several branches or assignments may yield the same name; report it once
    return templateNameLiterals(expression).map { it.name }.distinct()
}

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
) {
    constructor(literal: StringLiteralExpression, throughVariable: Boolean) :
        this(literal, throughVariable, literal.contents)
}

/**
 * Every string literal a template expression can evaluate to, by the rules of
 * [templateNamesFromExpression], in source order of the expression and including repeats.
 */
fun templateNameLiterals(expression: PsiElement?): List<TemplateNameLiteral> =
    templateNameLiterals(expression, HashSet(), throughVariable = false)

/**
 * Walk up from a clicked string literal through ternary branches, match arm bodies,
 * parentheses and concatenations to the outermost expression that forms the whole template
 * argument.
 *
 * Returns null when the literal is in a position that is never a template name, such as
 * the condition of a ternary or the condition of a match arm.
 *
 * Shared by TemplateGotoDeclarationHandler and ElementGotoDeclarationHandler so a click on
 * a branch literal navigates the same way for render(), setTemplate() and element().
 */
fun templateArgumentFromLiteral(stringLiteral: StringLiteralExpression): PsiElement? {
    var current: PsiElement = stringLiteral
    while (true) {
        val parent = current.parent ?: return null
        current = when (parent) {
            is TernaryExpression -> {
                if (parent.condition == current) return null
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

private fun templateNameLiterals(
    expression: PsiElement?,
    visited: MutableSet<AssignmentExpression>,
    throughVariable: Boolean,
): List<TemplateNameLiteral> {
    return when (expression) {
        null -> emptyList()
        is StringLiteralExpression ->
            if (expression.node.isInterpolatedString()) expandedLiterals(expression, visited, throughVariable)
            else listOf(TemplateNameLiteral(expression, throughVariable))
        is Variable -> templateNameLiteralsOfVariable(expression, visited)
        is TernaryExpression ->
            templateNameLiterals(expression.trueVariant, visited, throughVariable) +
                templateNameLiterals(expression.falseVariant, visited, throughVariable)
        is PhpMatchExpression ->
            // getMatchArms() may or may not include the default arm depending on plugin version
            (expression.matchArms + listOfNotNull(expression.defaultMatchArm))
                .distinct()
                .flatMap { templateNameLiterals(it.bodyExpression, visited, throughVariable) }
        is ParenthesizedExpression -> templateNameLiterals(expression.argument, visited, throughVariable)
        else ->
            if (expression.node.isConcatenation()) expandedLiterals(expression, visited, throughVariable)
            else emptyList()
    }
}

// A name for each combination of the values of the parts [joined], an interpolated literal or
// a concatenation, is joined from:
private fun expandedLiterals(
    joined: PsiElement,
    visited: MutableSet<AssignmentExpression>,
    throughVariable: Boolean,
): List<TemplateNameLiteral> {
    val parts = joined.node.joinedParts() ?: return emptyList()
    // Each value is its text and the literals it came from:
    val partValues = parts.map { part ->
        when (part) {
            is StringPart.Text -> listOf(part.text to emptyList())
            is StringPart.Hole ->
                templateNameLiterals(part.node.psi, visited, throughVariable)
                    .map { it.name to listOf(it.literal) + it.holeLiterals }
        }
    }
    return expandNames(partValues) { it.first }.map { expanded ->
        TemplateNameLiteral(joined, throughVariable, expanded.name, expanded.values.flatMap { it.second })
    }
}

/**
 * The plain `$name = <expr>` assignments that textually precede a use of `$name` in the same
 * scope (method, function, closure, or file), in source order. `$this` has none.
 */
fun precedingAssignments(variable: Variable): List<AssignmentExpression> {
    val name = variable.name
    if (name == "this") {
        return emptyList()
    }
    val scope: PsiElement = PsiTreeUtil.getParentOfType(variable, Function::class.java)
        ?: variable.containingFile
        ?: return emptyList()
    val useOffset = variable.textRange.startOffset

    return PsiTreeUtil.findChildrenOfType(scope, AssignmentExpression::class.java)
        .filter { assignment ->
            assignment !is SelfAssignmentExpression &&
                (assignment.variable as? Variable)?.name == name &&
                assignment.textRange.startOffset < useOffset &&
                PsiTreeUtil.getParentOfType(assignment, Function::class.java) == (scope as? Function)
        }
        .sortedBy { it.textRange.startOffset }
}

/**
 * Resolve a `$name` use to the template names of every plain `$name = <expr>` assignment
 * that textually precedes the use in the same scope (method, function, closure, or file).
 * All preceding assignments count, so both branches of an if/else are found; a stale
 * earlier value after a sequential reassignment is included too, which is preferred over
 * missing a branch.
 *
 * Not resolved: `$this`, method parameters, properties, `.=` and other compound
 * assignments, or anything assigned in a nested closure. Arrow functions (`fn() => ...`)
 * are treated as their own scope like closures, so a variable assigned in the enclosing
 * method is not resolved inside one even though PHP captures it by value. This is a
 * known simplification.
 *
 * The visited set holds assignments already expanded on the current path and stops
 * cycles such as `$a = $b; $b = $a;` or `$a = $a ?: 'x'`.
 */
private fun templateNameLiteralsOfVariable(
    variable: Variable,
    visited: MutableSet<AssignmentExpression>
): List<TemplateNameLiteral> {
    val result = mutableListOf<TemplateNameLiteral>()
    for (assignment in precedingAssignments(variable)) {
        if (!visited.add(assignment)) {
            continue
        }
        result += templateNameLiterals(assignment.value, visited, throughVariable = true)
        visited.remove(assignment)
    }
    return result
}
