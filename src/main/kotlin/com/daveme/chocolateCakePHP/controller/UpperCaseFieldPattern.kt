package com.daveme.chocolateCakePHP.controller

import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.startsWithUppercaseCharacter
import com.intellij.patterns.PatternCondition
import com.intellij.util.ProcessingContext
import com.jetbrains.php.lang.psi.elements.FieldReference

/**
 * A field named as CakePHP names a table, model, component or helper, in upper camel case.
 */
object UpperCaseFieldPattern : PatternCondition<FieldReference>("UpperCaseFieldPattern") {
    override fun accepts(fieldReference: FieldReference, context: ProcessingContext): Boolean {
        val settings = Settings.getInstance(fieldReference.project)
        if (!settings.enabled) {
            return false
        }
        return fieldReference.name?.startsWithUppercaseCharacter() ?: false
    }
}
