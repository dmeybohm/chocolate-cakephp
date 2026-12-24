package com.daveme.chocolateCakePHP.core

import com.intellij.openapi.project.Project
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.resolve.types.PhpType

/**
 * This type with its signatures resolved by the PHP index, or unchanged when it is complete.
 */
fun PhpType.lookupCompleteType(
    project: Project,
    phpIndex: PhpIndex,
    visited: Set<String>?
): PhpType {
    return if (this.isComplete) {
        this
    } else {
        phpIndex.completeType(project, this, visited)
    }
}

fun PhpType.lookupCompleteType(
    project: Project,
    visited: Set<String>?
): PhpType {
    return if (this.isComplete) {
        this
    } else {
        val phpIndex = PhpIndex.getInstance(project)
        return lookupCompleteType(project, phpIndex, visited)
    }
}
