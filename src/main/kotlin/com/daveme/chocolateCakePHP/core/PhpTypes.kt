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
): PhpType =
    if (this.isComplete) {
        this
    } else {
        phpIndex.completeType(project, this, visited)
    }

/**
 * This type with its signatures resolved by the PHP index of [project], or unchanged when it is
 * complete.
 */
fun PhpType.lookupCompleteType(project: Project, visited: Set<String>?): PhpType =
    if (this.isComplete) this else lookupCompleteType(project, PhpIndex.getInstance(project), visited)
