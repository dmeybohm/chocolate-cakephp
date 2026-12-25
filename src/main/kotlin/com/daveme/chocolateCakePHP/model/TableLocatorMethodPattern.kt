package com.daveme.chocolateCakePHP.model

import com.daveme.chocolateCakePHP.cake.isProbablyCellClass
import com.daveme.chocolateCakePHP.cake.isProbablyControllerClass
import com.daveme.chocolateCakePHP.cake.isProbablyTableLocatorClass
import com.daveme.chocolateCakePHP.cake.isProbablyTableRegistryClass
import com.daveme.chocolateCakePHP.core.Settings
import com.intellij.patterns.PatternCondition
import com.intellij.util.ProcessingContext
import com.jetbrains.php.lang.psi.elements.MethodReference

/**
 * A call that gives a table by its name:
 *
 *     $this->getTableLocator()->get("Movies")
 *     $this->fetchTable("Movies"), in a controller or a cell
 *     TableRegistry::getTableLocator()->get("Movies")
 *     TableRegistry::get("Movies")
 */
object TableLocatorMethodPattern :
    PatternCondition<MethodReference>("TableLocatorMethodPattern") {
    override fun accepts(methodReference: MethodReference, context: ProcessingContext): Boolean {
        if (!"get".equals(methodReference.name, ignoreCase = true) &&
            !"fetchTable".equals(methodReference.name, ignoreCase = true)
        ) {
            return false
        }
        val settings =
            Settings.getInstance(methodReference.project)
        if (!settings.cakeThreeOrLaterEnabled) {
            return false
        }
        val type = methodReference.classReference?.type ?: return false
        return type.isProbablyTableLocatorClass() ||
            type.isProbablyControllerClass() ||
            type.isProbablyCellClass() ||
            type.isProbablyTableRegistryClass()
    }
}
