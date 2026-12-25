package com.daveme.chocolateCakePHP.core

import com.intellij.openapi.project.Project
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.resolve.types.PhpType
import com.jetbrains.php.lang.psi.resolve.types.PhpTypeSignatureKey

private val CLASS_RECEIVER_KEYS = setOf(
    PhpTypeSignatureKey.CLASS.keyChar,
    PhpTypeSignatureKey.POLYMORPHIC_CLASS.keyChar,
)

/**
 * A field signature that completes to nothing. An empty type would leave the field to native
 * resolution instead.
 */
val UNRESOLVABLE_FIELD_SIGNATURE = "#${PhpTypeSignatureKey.FIELD.keyChar}"

/**
 * The character that marks a type signature of this kind, after the leading `#`.
 */
val PhpTypeSignatureKey.keyChar: Char
    get() = sign("")[1]

/**
 * What a native field signature says: the signature of the receiver, and the name of the field.
 */
data class FieldSignatureParts(val receiver: String, val fieldName: String)

/**
 * The receiver signature and field name of a native field signature, such as
 * `#C\\App\\Controller\\MoviesController` and `Movies` for
 * `#P#C\\App\\Controller\\MoviesController.Movies`.
 */
fun fieldSignatureParts(expression: String): FieldSignatureParts? {
    if (expression.length < 6 || expression[2] != '#') {
        return null
    }
    val separator = expression.lastIndexOf('.')
    if (separator < 5) {
        return null
    }
    return FieldSignatureParts(expression.substring(2, separator), expression.substring(separator + 1))
}

/**
 * The class a receiver signature names, or null when it has to be resolved.
 */
fun classOfReceiverSignature(receiver: String): String? {
    if (receiver[1] !in CLASS_RECEIVER_KEYS || receiver.getOrNull(2) != '\\') {
        return null
    }
    return receiver.substring(2)
}

/**
 * The classes a receiver signature resolves to.
 */
fun classesOfReceiverSignature(project: Project, phpIndex: PhpIndex, receiver: String): List<String> =
    PhpType().add(receiver).lookupCompleteType(project, phpIndex, null).types
        .filter { it.startsWith("\\") && !PhpType.isPrimitiveType(it) }
