package com.daveme.chocolateCakePHP.controller

import com.daveme.chocolateCakePHP.cake.ActionOwnerPath
import com.daveme.chocolateCakePHP.core.Settings
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiFile

data class RelatedLookupInfo(
    val project: Project,
    val settings: Settings,
    val ownerPath: ActionOwnerPath,
    val file: PsiFile,
)
