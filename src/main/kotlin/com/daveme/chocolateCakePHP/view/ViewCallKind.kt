package com.daveme.chocolateCakePHP.view

import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.Variable

/**
 * A call on `$this` that names a view file: `$this->element('sidebar')` or
 * `$this->render('index')`.
 */
enum class ViewCallKind(val methodName: String) {
    ELEMENT("element"),
    RENDER("render");

    companion object {
        /**
         * The kind of [call], or null when it is neither.
         */
        fun of(call: MethodReference): ViewCallKind? {
            if ((call.firstChild as? Variable)?.name != "this") {
                return null
            }
            return values().find { it.methodName.equals(call.name, ignoreCase = true) }
        }
    }
}
