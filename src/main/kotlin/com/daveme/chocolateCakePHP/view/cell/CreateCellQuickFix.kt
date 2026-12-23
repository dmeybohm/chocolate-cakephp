package com.daveme.chocolateCakePHP.view.cell

import com.intellij.codeInsight.intention.preview.IntentionPreviewInfo
import com.intellij.codeInspection.LocalQuickFix
import com.intellij.codeInspection.ProblemDescriptor
import com.intellij.openapi.project.Project
import com.jetbrains.php.lang.psi.elements.MethodReference

/**
 * Creates the class of a missing cell, and the templates its call renders.
 */
class CreateCellQuickFix(private val cellLabel: String) : LocalQuickFix {

    override fun getName(): String = "Create cell '$cellLabel'..."

    override fun getFamilyName(): String = "Create cell"

    override fun startInWriteAction(): Boolean = false

    override fun generatePreview(project: Project, previewDescriptor: ProblemDescriptor): IntentionPreviewInfo =
        IntentionPreviewInfo.EMPTY

    override fun applyFix(project: Project, descriptor: ProblemDescriptor) {
        val call = descriptor.psiElement?.parent?.parent as? MethodReference ?: return
        val missingCell = MissingCell.of(call) ?: return
        createMissingCell(project, missingCell)
    }
}
