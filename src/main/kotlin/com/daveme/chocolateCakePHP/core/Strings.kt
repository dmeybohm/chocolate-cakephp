package com.daveme.chocolateCakePHP.core

fun String.startsWithUppercaseCharacter(): Boolean =
    this.isNotEmpty() && Character.isUpperCase(this[0])

/**
 * This string without [end], or unchanged when it does not end in it.
 */
fun String.removeFromEnd(end: String, ignoreCase: Boolean = false): String =
    if (end == "" || !this.endsWith(end, ignoreCase)) {
        this
    } else {
        this.substring(0, this.length - end.length)
    }

/**
 * This string without [start], or unchanged when it does not start with it.
 */
fun String.removeFromStart(start: String, ignoreCase: Boolean = false): String =
    if (start == "" || !this.startsWith(start, ignoreCase = ignoreCase)) {
        this
    } else {
        this.substring(start.length)
    }

/**
 * This class name with a leading backslash, as the PHP index writes it.
 */
fun String.absoluteClassName(): String =
    if (this.startsWith("\\")) {
        this
    } else {
        "\\${this}"
    }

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
