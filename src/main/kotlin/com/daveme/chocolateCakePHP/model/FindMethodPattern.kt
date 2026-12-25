package com.daveme.chocolateCakePHP.model

import com.daveme.chocolateCakePHP.cake.isProbablyControllerClass
import com.daveme.chocolateCakePHP.cake.isProbablyQueryObject
import com.daveme.chocolateCakePHP.cake.isProbablyTableClass
import com.daveme.chocolateCakePHP.core.Settings
import com.intellij.patterns.PatternCondition
import com.intellij.util.ProcessingContext
import com.jetbrains.php.lang.psi.elements.MethodReference

/**
 * A `find()` call on a table or a query, such as `$this->Movies->find('published')`.
 */
object FindMethodPattern :
    PatternCondition<MethodReference>("FindMethodPattern") {
    override fun accepts(
        methodReference: MethodReference,
        context: ProcessingContext
    ): Boolean {
        if (!"find".equals(methodReference.name, ignoreCase = true)) {
            return false
        }
        val settings =
            Settings.getInstance(methodReference.project)
        if (!settings.cakeThreeOrLaterEnabled) {
            return false
        }
        val classRefType = methodReference.classReference?.type ?: return false
        return classRefType.isProbablyControllerClass() ||
            classRefType.isProbablyTableClass() ||
            classRefType.isProbablyQueryObject()
    }
}
