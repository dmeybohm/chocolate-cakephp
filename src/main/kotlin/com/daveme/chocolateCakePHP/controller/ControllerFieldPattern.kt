package com.daveme.chocolateCakePHP.controller

import com.daveme.chocolateCakePHP.cake.isProbablyControllerClass
import com.daveme.chocolateCakePHP.core.Settings
import com.intellij.patterns.PatternCondition
import com.intellij.util.ProcessingContext
import com.jetbrains.php.lang.psi.elements.FieldReference

/**
 * A field read from a controller, such as `$this->Flash`.
 */
object ControllerFieldPattern : PatternCondition<FieldReference>("ControllerFieldPattern") {
    override fun accepts(fieldReference: FieldReference, context: ProcessingContext): Boolean {
        val settings = Settings.getInstance(fieldReference.project)
        if (!settings.enabled) {
            return false
        }
        val classRefType = fieldReference.classReference?.type ?: return false

        return classRefType.isProbablyControllerClass()
    }
}
