package com.daveme.chocolateCakePHP.controller

import com.daveme.chocolateCakePHP.cake.ActionOwnerPath
import com.daveme.chocolateCakePHP.core.Settings
import com.intellij.psi.PsiFile

/**
 * The controller or cell file whose templates are looked up.
 */
data class RelatedLookupInfo(
    val settings: Settings,
    val ownerPath: ActionOwnerPath,
    val file: PsiFile,
)
