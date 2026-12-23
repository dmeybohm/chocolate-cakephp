package com.daveme.chocolateCakePHP.view.variable.index

import com.daveme.chocolateCakePHP.php.plainContents
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.jetbrains.php.lang.psi.elements.ArrayCreationExpression
import com.jetbrains.php.lang.psi.elements.FunctionReference
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression
import com.jetbrains.php.lang.psi.elements.Variable

/**
 * Kinds whose entry names an indirection variable (`set($vars)`), not a view variable.
 */
internal val DYNAMIC_KINDS = setOf(
    VarKind.VARIABLE_ARRAY,
    VarKind.VARIABLE_COMPACT,
    VarKind.VARIABLE_PAIR,
    VarKind.MIXED_TUPLE
)

/**
 * The concrete entries an indirect one stands for, read with PSI from the assignment it
 * points at:
 *
 *   $vars = ['movie' => $m, 'year' => 2010]; $this->set($vars);        -> ARRAY entries movie, year
 *   $vars = compact('genre', 'rating');      $this->element('x', $vars) -> COMPACT entries genre, rating
 *
 * The returned entries carry offsets into the assignment, so they resolve types exactly like
 * their literal counterparts. Shapes that cannot be read this way (MIXED_TUPLE, a variable
 * holding a string) yield name-only entries that resolve to `mixed`.
 */
private fun expandDynamicEntry(rawVar: RawViewVar, sourceFile: PsiFile?): List<RawViewVar> {
    if (sourceFile == null || rawVar.varKind !in DYNAMIC_KINDS) {
        return emptyList()
    }
    if (rawVar.varKind == VarKind.VARIABLE_ARRAY || rawVar.varKind == VarKind.VARIABLE_COMPACT) {
        val assignment = lastAssignmentBefore(sourceFile, rawVar.varHandle.symbolName, rawVar.varHandle.offset)
        when (val value = assignment?.value) {
            is ArrayCreationExpression -> return value.hashElements.mapNotNull { hashElement ->
                val key = (hashElement.key as? StringLiteralExpression)?.plainContents() ?: return@mapNotNull null
                val valueExpression = hashElement.value ?: return@mapNotNull null
                RawViewVar(key, VarKind.ARRAY, hashElement.textRange.startOffset, handleForPsiValue(valueExpression))
            }
            is FunctionReference -> if (value.name.equals("compact", ignoreCase = true)) {
                return (value.parameterList?.parameters ?: emptyArray())
                    .filterIsInstance<StringLiteralExpression>()
                    .mapNotNull { param ->
                        val name = param.plainContents() ?: return@mapNotNull null
                        val offset = param.textRange.startOffset
                        RawViewVar(name, VarKind.COMPACT, offset, VarHandle(SourceKind.LOCAL, name, offset))
                    }
            }
            else -> {}
        }
    }
    return extractVariableNamesFromDynamicPattern(rawVar, sourceFile).map { name ->
        RawViewVar(name, rawVar.varKind, rawVar.offset, VarHandle(SourceKind.UNKNOWN, name, rawVar.varHandle.offset))
    }
}

/**
 * A VarHandle for a value expression seen through PSI; mirrors
 * ViewVariableArgumentParser.valueHandle.
 */
private fun handleForPsiValue(value: PsiElement): VarHandle {
    val offset = value.textRange.startOffset
    val text = value.text.trim()
    return when {
        value is Variable -> VarHandle(SourceKind.LOCAL, value.name, offset)
        value is StringLiteralExpression -> VarHandle(SourceKind.LITERAL, value.contents, offset)
        text == "true" || text == "false" || text == "null" || text.toDoubleOrNull() != null ->
            VarHandle(SourceKind.LITERAL, text, offset)
        else -> VarHandle(SourceKind.EXPRESSION, text, offset)
    }
}

/**
 * [rawVar] itself, or for an indirect entry the concrete entries it stands for.
 */
internal fun concreteEntries(rawVar: RawViewVar, sourceFile: PsiFile?): List<RawViewVar> =
    if (rawVar.varKind in DYNAMIC_KINDS) expandDynamicEntry(rawVar, sourceFile) else listOf(rawVar)

/**
 * Extract variable names from dynamic pattern entries.
 * Dispatches to appropriate extraction method based on VarKind.
 *
 * Phase 2: Supports VARIABLE_ARRAY
 * Phase 3: Supports VARIABLE_COMPACT
 * Phase 4: Supports VARIABLE_PAIR
 * Phase 5: Supports MIXED_TUPLE
 */
private fun extractVariableNamesFromDynamicPattern(
    rawVar: RawViewVar,
    sourceFile: PsiFile?
): Set<String> {
    if (sourceFile == null) return emptySet()

    return when (rawVar.varKind) {
        VarKind.VARIABLE_ARRAY -> extractVariableArrayNames(rawVar, sourceFile)
        VarKind.VARIABLE_COMPACT -> extractVariableCompactNames(rawVar, sourceFile)
        VarKind.VARIABLE_PAIR -> extractVariablePairName(rawVar, sourceFile)
        VarKind.MIXED_TUPLE -> extractMixedTupleName(rawVar, sourceFile)
        else -> emptySet()
    }
}

/**
 * Extract variable names from VARIABLE_ARRAY pattern.
 * Example: $vars = ['movie' => ..., 'actors' => ...]; $this->set($vars);
 * Returns: ["movie", "actors"]
 *
 * Note: Currently the indexer marks VARIABLE_ARRAY, VARIABLE_COMPACT, and VARIABLE_PAIR as VARIABLE_ARRAY,
 * so this function checks the assignment value type and delegates appropriately.
 */
private fun extractVariableArrayNames(
    rawVar: RawViewVar,
    sourceFile: PsiFile
): Set<String> {
    // Find the last assignment to this variable before the $this->set() call
    val relevantAssignment = lastAssignmentBefore(sourceFile, rawVar.varHandle.symbolName, rawVar.varHandle.offset)
        ?: return emptySet()

    val value = relevantAssignment.value ?: return emptySet()

    // Check if this is actually a compact() call (indexer doesn't distinguish yet)
    if (value is FunctionReference && value.name.equals("compact", ignoreCase = true)) {
        return extractVariableCompactNames(rawVar, sourceFile)
    }

    // Check if this is actually a string literal (VARIABLE_PAIR pattern)
    if (value is StringLiteralExpression) {
        return extractVariablePairName(rawVar, sourceFile)
    }

    // Extract keys from the array assignment: $vars = ['movie' => ..., 'actors' => ...]
    if (value !is ArrayCreationExpression) return emptySet()

    val keys = mutableSetOf<String>()
    for (hashElement in value.hashElements) {
        val key = hashElement.key
        if (key is StringLiteralExpression) {
            key.plainContents()?.let { keys.add(it) }
        }
    }

    return keys
}

/**
 * Extract variable names from VARIABLE_COMPACT pattern.
 * Example: $vars = compact('movie', 'actors'); $this->set($vars);
 * Returns: ["movie", "actors"]
 */
private fun extractVariableCompactNames(
    rawVar: RawViewVar,
    sourceFile: PsiFile
): Set<String> {
    // Find assignment: $vars = compact('movie', 'actors')
    val relevantAssignment = lastAssignmentBefore(sourceFile, rawVar.varHandle.symbolName, rawVar.varHandle.offset)
        ?: return emptySet()

    val value = relevantAssignment.value
    if (value !is FunctionReference || !value.name.equals("compact", ignoreCase = true)) return emptySet()

    // Extract string parameters from compact()
    val keys = mutableSetOf<String>()
    val parameterList = value.parameterList ?: return emptySet()
    for (param in parameterList.parameters) {
        if (param is StringLiteralExpression) {
            param.plainContents()?.let { keys.add(it) }
        }
    }

    return keys
}

/**
 * Extract variable names from VARIABLE_PAIR pattern.
 * Example: $key = 'movie'; $this->set($key, $val);
 * Returns: ["movie"]
 */
private fun extractVariablePairName(
    rawVar: RawViewVar,
    sourceFile: PsiFile
): Set<String> {
    // Find assignment: $key = 'movie'
    val relevantAssignment = lastAssignmentBefore(sourceFile, rawVar.varHandle.symbolName, rawVar.varHandle.offset)
        ?: return emptySet()

    // Check if value is a string literal
    val value = relevantAssignment.value
    if (value is StringLiteralExpression) {
        return setOfNotNull(value.plainContents())
    }

    // Could also be a parameter - check method params
    // Note: We can't determine the value from parameter at this point
    // as it would need to analyze call sites (too expensive)
    return emptySet()
}

/**
 * Extract variable names from MIXED_TUPLE pattern.
 * Example: $key = 'studio'; $val = 'Warner Bros'; $this->set($key, $val);
 * Returns: ["studio"]
 *
 * The symbolName format is "keyVarName|valVarName" (e.g., "key|val")
 * We need to find the assignment to the key variable to get the actual variable name.
 */
private fun extractMixedTupleName(
    rawVar: RawViewVar,
    sourceFile: PsiFile
): Set<String> {
    // Parse the symbolName to get both variable names
    val parts = rawVar.varHandle.symbolName.split("|")
    if (parts.size != 2) return emptySet()

    val keyVariableName = parts[0]
    if (keyVariableName.isEmpty()) return emptySet()

    // Find assignment: $key = 'studio'
    val relevantAssignment = lastAssignmentBefore(sourceFile, keyVariableName, rawVar.varHandle.offset)
        ?: return emptySet()

    // Check if value is a string literal
    val value = relevantAssignment.value
    if (value is StringLiteralExpression) {
        return setOfNotNull(value.plainContents())
    }

    return emptySet()
}
