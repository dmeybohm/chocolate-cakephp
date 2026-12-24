package com.daveme.chocolateCakePHP.core

import com.jetbrains.php.lang.psi.resolve.types.PhpTypeSignatureKey

/**
 * The character that marks a type signature of this kind, after the leading `#`.
 */
val PhpTypeSignatureKey.keyChar: Char
    get() = sign("")[1]

/**
 * The part of this string between two indexes, or null when either is out of range.
 */
fun String.substringOrNull(startIndex: Int, endIndex: Int = length): String? {
    return if (startIndex in 0..length && endIndex in startIndex..length) {
        substring(startIndex, endIndex)
    } else {
        null
    }
}
