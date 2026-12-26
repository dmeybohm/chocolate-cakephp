package com.daveme.chocolateCakePHP.core

fun String.startsWithUppercaseCharacter(): Boolean =
    isNotEmpty() && Character.isUpperCase(this[0])

/**
 * This string without [end], or unchanged when it does not end in it.
 */
fun String.removeFromEnd(end: String, ignoreCase: Boolean = false): String =
    if (end == "" || !endsWith(end, ignoreCase)) {
        this
    } else {
        substring(0, length - end.length)
    }

/**
 * This string without [start], or unchanged when it does not start with it.
 */
fun String.removeFromStart(start: String, ignoreCase: Boolean = false): String =
    if (start == "" || !startsWith(start, ignoreCase = ignoreCase)) {
        this
    } else {
        substring(start.length)
    }

/**
 * This class name with a leading backslash, as the PHP index writes it.
 */
fun String.absoluteClassName(): String =
    if (startsWith("\\")) {
        this
    } else {
        "\\${this}"
    }

/**
 * The part of this string between two indexes, or null when either is out of range.
 */
fun String.substringOrNull(startIndex: Int, endIndex: Int = length): String? =
    if (startIndex in 0..length && endIndex in startIndex..length) {
        substring(startIndex, endIndex)
    } else {
        null
    }
