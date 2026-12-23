package com.daveme.chocolateCakePHP.php

import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.AssignmentExpression
import com.jetbrains.php.lang.psi.elements.Function
import com.jetbrains.php.lang.psi.elements.SelfAssignmentExpression
import com.jetbrains.php.lang.psi.elements.Variable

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
