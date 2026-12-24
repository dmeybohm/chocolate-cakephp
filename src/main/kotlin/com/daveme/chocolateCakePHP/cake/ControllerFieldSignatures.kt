package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.core.startsWithUppercaseCharacter
import com.jetbrains.php.lang.psi.elements.FieldReference

/**
 * The key of the type signatures deferred for the fields of a controller.
 */
const val CONTROLLER_FIELD_SIGNATURE_KEY = '\u8312'

internal const val CONFIGURED_FIELD_MARKER = 'c'

fun isConfiguredFieldSignature(type: String): Boolean =
    type.startsWith("#$CONTROLLER_FIELD_SIGNATURE_KEY$CONFIGURED_FIELD_MARKER")

/**
 * The deferred signature of a field on a controller, completed against the
 * members the controller is configured to load.
 */
fun configuredFieldSignature(controllerClass: String, fieldName: String): String =
    "#$CONTROLLER_FIELD_SIGNATURE_KEY$CONFIGURED_FIELD_MARKER$controllerClass$CONTROLLER_FIELD_SIGNATURE_KEY$fieldName"

/**
 * The deferred signatures of `$receiver->Field`, one for each controller class the receiver
 * may be.
 */
fun configuredFieldSignatures(fieldReference: FieldReference): List<String> {
    val fieldName = fieldReference.name ?: return emptyList()
    if (!fieldName.startsWithUppercaseCharacter() || fieldReference.firstChild is FieldReference) {
        return emptyList()
    }
    return fieldReference.classReference?.type?.filterUnknown()?.types.orEmpty()
        .filter { it.isAnyControllerClass() && it.startsWith("\\") }
        .map { configuredFieldSignature(it, fieldName) }
}
