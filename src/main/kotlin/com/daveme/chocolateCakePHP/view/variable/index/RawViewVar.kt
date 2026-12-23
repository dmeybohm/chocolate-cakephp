package com.daveme.chocolateCakePHP.view.variable.index

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.php.PRIMITIVE_TYPES
import com.daveme.chocolateCakePHP.php.findElementAt
import com.daveme.chocolateCakePHP.view.template.viewFileOf
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.jetbrains.php.lang.psi.elements.ArrayCreationExpression
import com.jetbrains.php.lang.psi.elements.ParameterList
import com.jetbrains.php.lang.psi.elements.PhpTypedElement
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression
import com.jetbrains.php.lang.psi.resolve.types.PhpType

// The different kinds of $this->set() assignments we can detect syntactically
enum class VarKind {
    PAIR,           // $this->set('name', $value)
    ARRAY,          // $this->set(['name' => $value])  
    COMPACT,        // $this->set(compact('value'))
    TUPLE,          // $this->set(['name1', 'name2'], [$val1, $val2])
    VARIABLE_PAIR,  // $this->set($var, $value) 
    VARIABLE_ARRAY, // $this->set($arrayVar) where $arrayVar = ['key' => 'val']
    VARIABLE_COMPACT, // $this->set($compactVar) where $compactVar = compact('var')
    MIXED_TUPLE     // $this->set($keysVar, $valsVar) where either param could be variable or array
}

// The different sources where the value side of $this->set() comes from
enum class SourceKind {
    PARAM,      // comes from a method parameter
    LOCAL,      // comes from a local variable assigned earlier in the method
    PROPERTY,   // comes from an object property reference like $this->foo
    LITERAL,    // comes from a literal value like 'string' or 123
    EXPRESSION, // comes from any typed expression (method calls, property access, variables, etc.)
    MIXED_ASSIGNMENT, // comes from mixed tuple assignment requiring further resolution
    UNKNOWN     // couldn't determine syntactically
}

// Handle that describes both the syntax form and value source for type resolution
data class VarHandle(
    val sourceKind: SourceKind,
    val symbolName: String,      // The symbol to resolve (e.g. "foo" for $foo)
    val offset: Int              // Location for navigation
)

// Lightweight, resolve-free DTO for index storage with embedded type resolution capability
// Contains only syntax-level facts, no type resolution during indexing
data class RawViewVar(
    val variableName: String,
    val varKind: VarKind,
    val offset: Int,
    val varHandle: VarHandle // Describes where the value comes from for type resolution
) {
    // Type resolution happens ONLY when needed, with full PSI context
    fun resolveType(project: Project, sourceFile: PsiFile? = null): PhpType {
        return when (varKind) {
            VarKind.PAIR -> resolvePairType(project, sourceFile)
            VarKind.ARRAY -> resolveArrayType(project, sourceFile)
            VarKind.COMPACT -> resolveCompactType(project, sourceFile)
            VarKind.TUPLE -> resolveTupleType()
            VarKind.VARIABLE_PAIR -> resolveVariablePairType()
            VarKind.VARIABLE_ARRAY -> resolveVariableArrayType()
            VarKind.VARIABLE_COMPACT -> resolveVariableCompactType()
            VarKind.MIXED_TUPLE -> resolveMixedTupleType()
        }
    }
    
    private fun resolvePairType(project: Project, sourceFile: PsiFile?): PhpType {
        // For PAIR: $this->set('name', $value)
        // Use varHandle to find $value and resolve its type
        return resolveByHandle(project, sourceFile, VarKind.PAIR)
    }

    private fun resolveArrayType(project: Project, sourceFile: PsiFile?): PhpType {
        // For ARRAY: $this->set(['name' => $value])
        // Use varHandle to find $value and resolve its type
        return resolveByHandle(project, sourceFile, VarKind.ARRAY)
    }

    private fun resolveCompactType(project: Project, sourceFile: PsiFile?): PhpType {
        // For COMPACT: $this->set(compact('varName'))
        // Use varHandle to find $varName and resolve its type
        return resolveByHandle(project, sourceFile, VarKind.COMPACT)
    }
    
    private fun resolveTupleType(): PhpType {
        // TODO: Use PSI to resolve tuple assignment types
        return createFallbackType()
    }
    
    private fun resolveVariablePairType(): PhpType {
        // TODO: Use PSI to resolve indirect variable assignment
        return createFallbackType()
    }
    
    private fun resolveVariableArrayType(): PhpType {
        // TODO: Use PSI to resolve indirect array assignment
        return createFallbackType()
    }
    
    private fun resolveVariableCompactType(): PhpType {
        // TODO: Use PSI to resolve indirect compact assignment
        return createFallbackType()
    }
    
    private fun resolveMixedTupleType(): PhpType {
        // TODO: Use PSI to resolve mixed tuple assignment like $this->set($keysVar, $valsVar)
        // This requires finding assignments to both variables and pairing them up
        return createFallbackType()
    }
    
    // Central method that resolves types based on VarHandle information
    private fun resolveByHandle(project: Project, sourceFile: PsiFile?, varKind: VarKind): PhpType {
        return when (varHandle.sourceKind) {
            SourceKind.PARAM -> {
                // Parameters are resolved the same way as locals
                // resolveLocalVariableType checks both assignments and parameters
                resolveLocalVariableType(project, sourceFile)
            }
            SourceKind.LOCAL -> {
                resolveLocalVariableType(project, sourceFile)
            }
            SourceKind.PROPERTY -> {
                // TODO: Look for property access like $this->symbolName and get its type
                createFallbackType()
            }
            SourceKind.LITERAL -> {
                resolveLiteralType(sourceFile)
            }
            SourceKind.EXPRESSION -> {
                // Dispatch based on VarKind to handle different expression contexts
                when (varKind) {
                    VarKind.PAIR -> resolveExpressionTypeFromPair(project, sourceFile)
                    VarKind.ARRAY -> resolveExpressionTypeFromArray(project, sourceFile)
                    else -> createFallbackType() // For COMPACT, TUPLE, or other unsupported types
                }
            }
            SourceKind.MIXED_ASSIGNMENT -> {
                // TODO: Resolve mixed tuple assignment by finding variable assignments
                createFallbackType()
            }
            SourceKind.UNKNOWN -> createFallbackType()
        }
    }

    /**
     * Type of the local `$symbolName` whose use sits at the handle offset. The source may be a
     * controller method or a view file, so scope is "nearest function, else the file".
     *
     * Strategies, in order:
     *   1. the last plain assignment to the variable before the use, in the same scope;
     *   2. a parameter of the enclosing function with that name;
     *   3. the variable itself, typed by PhpStorm's inference. In a view file this re-enters
     *      ViewVariableTypeProvider, so a template `$movie` that the controller provided (or a
     *      `@var` docblock declares) carries its type into an element it is passed to;
     *   4. for a view file whose scope never mentions the variable (a `compact('name')` of a
     *      view var), the view file's own variable lookup.
     */
    private fun resolveLocalVariableType(project: Project, sourceFile: PsiFile?): PhpType {
        if (sourceFile == null) {
            return createFallbackType()
        }
        val symbolName = varHandle.symbolName
        val offset = varHandle.offset

        val assignment = lastAssignmentBefore(sourceFile, symbolName, offset)
        if (assignment != null) {
            val variable = assignment.variable
            if (variable is PhpTypedElement) {
                return variable.type.global(project)
            }
        }

        val parameter = scopeParameter(sourceFile, symbolName, offset)
        if (parameter != null) {
            return stripPrimitiveNamespaces(parameter.type)
        }

        val variable = scopeVariable(sourceFile, symbolName, offset)
        if (variable != null) {
            val inferred = variable.type.global(project)
            if (hasConcreteType(inferred)) {
                return inferred
            }
        }

        val viewVarType = lookupAsViewVariableOfFile(project, sourceFile, symbolName)
        if (viewVarType != null && hasConcreteType(viewVarType)) {
            return viewVarType
        }

        return createFallbackType()
    }

    /**
     * Parameter types can carry a namespace prefix on primitives; strip it.
     */
    private fun stripPrimitiveNamespaces(paramType: PhpType): PhpType {
        val cleanedType = PhpType()
        paramType.types.forEach { typeString ->
            val lastSegment = typeString.substringAfterLast('\\')
            val cleanedTypeString = if (lastSegment.lowercase() in PRIMITIVE_TYPES && typeString.contains('\\')) {
                lastSegment
            } else {
                typeString
            }
            cleanedType.add(cleanedTypeString)
        }
        return cleanedType
    }

    private fun hasConcreteType(type: PhpType): Boolean =
        type.types.any { it.removePrefix("\\").lowercase() != "mixed" }

    /**
     * When [sourceFile] is a view file, the type its own view variable lookup gives [symbolName].
     */
    private fun lookupAsViewVariableOfFile(project: Project, sourceFile: PsiFile, symbolName: String): PhpType? {
        val settings = Settings.getInstance(project)
        val file = sourceFile.originalFile.virtualFile ?: return null
        val viewFile = viewFileOf(project, settings, file) ?: return null
        return ViewVariableIndexService.lookupVariableTypeFromViewPathInSmartReadAction(
            project, settings, viewFile, symbolName
        )
    }

    private fun resolveLiteralType(sourceFile: PsiFile?): PhpType {
        if (sourceFile == null) {
            return createFallbackType()
        }

        // Find the PSI element at the offset (should be a literal value)
        val psiElementAtOffset = sourceFile.findElementAt(varHandle.offset)
        if (psiElementAtOffset == null) {
            return createFallbackType()
        }

        // Navigate up to find the actual literal expression
        // The offset might point to the content of a string literal, so we need to find the parent
        var current: PsiElement? = psiElementAtOffset
        while (current != null) {
            when (current) {
                is com.jetbrains.php.lang.psi.elements.StringLiteralExpression -> {
                    val result = PhpType()
                    result.add("string")
                    return result
                }
                is com.jetbrains.php.lang.psi.elements.PhpExpression -> {
                    // Check if it's a numeric literal by looking at the text
                    val text = current.text.trim()
                    when {
                        text == "true" || text == "false" -> {
                            val result = PhpType()
                            result.add("bool")
                            return result
                        }
                        text == "null" -> {
                            val result = PhpType()
                            result.add("null")
                            return result
                        }
                        text.toIntOrNull() != null -> {
                            val result = PhpType()
                            result.add("int")
                            return result
                        }
                        text.toDoubleOrNull() != null -> {
                            val result = PhpType()
                            result.add("float")
                            return result
                        }
                    }
                }
            }

            // Don't walk up too far - stop at statement level
            if (current is com.jetbrains.php.lang.psi.elements.Statement) {
                break
            }
            current = current.parent
        }

        // Couldn't determine literal type
        return createFallbackType()
    }

    private fun resolveExpressionTypeFromPair(project: Project, sourceFile: PsiFile?): PhpType {
        if (sourceFile == null) {
            return createFallbackType()
        }

        // Find the PSI element at the offset
        val psiElementAtOffset = sourceFile.findElementAt(varHandle.offset)
        if (psiElementAtOffset == null) {
            return createFallbackType()
        }

        // For PAIR syntax expressions (method calls, property access, variables, etc.),
        // we need to find the complete expression by walking up the tree until we hit a
        // ParameterList boundary.
        // Example: $this->set('name', $this->getTable()->get('Movies'))
        // This walks up from inner parts of chained calls to find the complete expression.

        var expressionElement: PsiElement? = psiElementAtOffset
        var current = psiElementAtOffset.parent

        while (current != null) {
            // Stop if we hit a parameter list - we've reached the boundary
            if (current is ParameterList) {
                break
            }
            expressionElement = current
            current = current.parent
        }

        // Get type from any PhpTypedElement (covers all expression types)
        if (expressionElement is PhpTypedElement) {
            return expressionElement.type.global(project)
        }

        // Couldn't resolve the expression type
        return createFallbackType()
    }

    private fun resolveExpressionTypeFromArray(project: Project, sourceFile: PsiFile?): PhpType {
        if (sourceFile == null) {
            return createFallbackType()
        }

        // Find the PSI element at the offset
        val psiElementAtOffset = sourceFile.findElementAt(varHandle.offset)
        if (psiElementAtOffset == null) {
            return createFallbackType()
        }

        // For ARRAY syntax, the offset points to an expression inside structural wrappers
        // Structure: ArrayCreationExpression → Hash array element → Array value → (wrapper?) → Expression
        // Example: $this->set(['name' => $this->property])
        // We need to walk up but stop at the great-grandchild of ArrayCreationExpression

        // Walk up the tree to find the expression, stopping when we're 3 levels below ArrayCreationExpression
        var expressionElement: PsiElement? = psiElementAtOffset
        var current = psiElementAtOffset.parent

        while (current != null) {
            // Check if current's grandparent is the ArrayCreationExpression boundary
            val grandparent = current.parent?.parent
            if (grandparent is com.jetbrains.php.lang.psi.elements.ArrayCreationExpression) {
                // Current is 2 levels down from ArrayCreationExpression
                // expressionElement is the great-grandchild - this is what we want!
                break
            }

            // Also stop if we hit the boundary directly (safety check)
            if (current is com.jetbrains.php.lang.psi.elements.ArrayCreationExpression) {
                break
            }

            expressionElement = current
            current = current.parent
        }

        // Get type from the expression element (should be the actual value, not a wrapper)
        if (expressionElement is PhpTypedElement) {
            return expressionElement.type.global(project)
        }

        return createFallbackType()
    }

    private fun createFallbackType(): PhpType {
        val fallbackType = PhpType()
        fallbackType.add("mixed")
        return fallbackType
    }
}
