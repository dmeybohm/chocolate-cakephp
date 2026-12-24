package com.daveme.chocolateCakePHP.core

import com.jetbrains.php.lang.psi.resolve.types.PhpTypeSignatureKey

/**
 * The character that marks a type signature of this kind, after the leading `#`.
 */
val PhpTypeSignatureKey.keyChar: Char
    get() = sign("")[1]

