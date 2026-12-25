package com.daveme.chocolateCakePHP.cell

import com.daveme.chocolateCakePHP.cake.CELL_TRAIT
import com.daveme.chocolateCakePHP.cake.VIEW_CLASS
import com.daveme.chocolateCakePHP.core.precedingAssignments
import com.intellij.patterns.PatternCondition
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.ProcessingContext
import com.jetbrains.php.lang.psi.elements.FieldReference
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.jetbrains.php.lang.psi.elements.Variable

/**
 * A call that makes a cell: `$this->cell('Inventory')` in a template or a class with `CellTrait`, or
 * `$this->_View->cell('Inventory')` in a helper.
 */
object CellMethodPattern :
    PatternCondition<MethodReference>("CellMethodPattern") {

    override fun accepts(
        methodReference: MethodReference,
        context: ProcessingContext
    ): Boolean {
        if (!methodReference.name.equals("cell", ignoreCase = true)) {
            return false
        }
        return when (val receiver = methodReference.firstChild) {
            is Variable -> receiver.name == "this" && thisHasCellTrait(methodReference)
            is FieldReference -> receiver.name == "_View" &&
                (receiver.firstChild as? Variable)?.name == "this"
            else -> false
        }
    }

    private fun thisHasCellTrait(methodReference: MethodReference): Boolean {
        val phpClass = PsiTreeUtil.getParentOfType(methodReference, PhpClass::class.java)
            ?: return true
        val visited = HashSet<String>()
        var current: PhpClass? = phpClass
        while (current != null && visited.add(current.fqn)) {
            if (current.fqn.equals(VIEW_CLASS, ignoreCase = true)) {
                return true
            }
            if (current.traits.any { it.fqn.equals(CELL_TRAIT, ignoreCase = true) }) {
                return true
            }
            current = current.superClass
        }
        return false
    }
}

/**
 * The `cell()` calls a receiver evaluates to: the call itself, or the `cell()` calls assigned to
 * a variable before its use in the same scope.
 */
fun cellCallsFromReceiver(receiver: PsiElement?): List<MethodReference> =
    when (receiver) {
        is MethodReference -> listOfNotNull(receiver.takeIf { CellMethodPattern.accepts(it, ProcessingContext()) })
        is Variable -> precedingAssignments(receiver)
            .mapNotNull { it.value as? MethodReference }
            .filter { CellMethodPattern.accepts(it, ProcessingContext()) }
        else -> emptyList()
    }
