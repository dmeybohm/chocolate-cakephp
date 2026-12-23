package com.daveme.chocolateCakePHP.ui

/**
 * A path typed into the settings, with backslashes taken as path separators.
 */
fun String.pathNormalize(): String =
    this.replace('\\', '/')
