package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.core.startsWithUppercaseCharacter
import com.jetbrains.php.lang.psi.elements.FieldReference

/**
 * The key of the type signatures deferred for the fields of a controller.
 */
const val CONTROLLER_FIELD_SIGNATURE_KEY = '\u8312'

private const val CONFIGURED_FIELD_MARKER = 'c'

fun isConfiguredFieldSignature(type: String): Boolean =
    type.startsWith("#$CONTROLLER_FIELD_SIGNATURE_KEY$CONFIGURED_FIELD_MARKER")

/**
 * The deferred signature of a field on a controller, completed against the
 * members the controller is configured to load.
 */
fun configuredFieldSignature(controllerClass: String, fieldName: String): String =
    "#$CONTROLLER_FIELD_SIGNATURE_KEY$CONFIGURED_FIELD_MARKER$controllerClass$CONTROLLER_FIELD_SIGNATURE_KEY$fieldName"

/**
 * The controller class and the field name of a signature [configuredFieldSignature] gave.
 */
fun configuredFieldSignatureParts(signature: String): Pair<String, String>? {
    if (!isConfiguredFieldSignature(signature)) {
        return null
    }
    val controllerClass = signature.substring(3).substringBefore(CONTROLLER_FIELD_SIGNATURE_KEY)
    val fieldName = signature.substring(3).substringAfter(CONTROLLER_FIELD_SIGNATURE_KEY, "")
    return if (controllerClass.isEmpty() || fieldName.isEmpty()) null else controllerClass to fieldName
}

/**
 * The deferred signature of a table read from another, such as `$this->Movies->Articles`.
 */
fun nestedTableSignature(firstFieldName: String, fieldName: String): String =
    "#$CONTROLLER_FIELD_SIGNATURE_KEY$firstFieldName$CONTROLLER_FIELD_SIGNATURE_KEY$fieldName"

/**
 * The names of the first field and the last of a signature [nestedTableSignature] gave.
 */
fun nestedTableSignatureParts(signature: String): Pair<String, String>? {
    if (!signature.startsWith("#$CONTROLLER_FIELD_SIGNATURE_KEY")) {
        return null
    }
    val delimiter = signature.indexOf(CONTROLLER_FIELD_SIGNATURE_KEY, 2)
    return if (delimiter < 0) null else signature.substring(2, delimiter) to signature.substring(delimiter + 1)
}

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
