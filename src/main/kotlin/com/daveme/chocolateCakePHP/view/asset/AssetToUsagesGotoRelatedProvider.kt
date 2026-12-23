package com.daveme.chocolateCakePHP.view.asset

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.navigation.CakeGotoRelatedItem
import com.daveme.chocolateCakePHP.view.element.isElementFile
import com.daveme.chocolateCakePHP.view.template.viewFileOf
import com.intellij.navigation.GotoRelatedItem
import com.intellij.navigation.GotoRelatedProvider
import com.intellij.openapi.project.DumbService
import com.intellij.psi.PsiElement

/**
 * Lists the view helper calls that include an asset file in the Related Symbol popup.
 */
class AssetToUsagesGotoRelatedProvider : GotoRelatedProvider() {

    override fun getItems(psiElement: PsiElement): List<GotoRelatedItem> {
        val project = psiElement.project
        if (DumbService.getInstance(project).isDumb) {
            return emptyList()
        }
        val settings = Settings.getInstance(project)
        if (!settings.enabled) {
            return emptyList()
        }
        val assetFile = psiElement.containingFile?.virtualFile ?: return emptyList()

        return assetUsages(project, settings, assetFile).map { literal ->
            val callingFile = literal.containingFile
            val virtualFile = callingFile.virtualFile
            val viewFile = viewFileOf(project, settings, virtualFile)
            val group = when {
                viewFile != null && viewFile.conventions.isLayoutKey(viewFile.templateKey) -> "Layouts"
                isElementFile(callingFile, settings) -> "Elements"
                else -> "Views"
            }
            CakeGotoRelatedItem(
                element = literal,
                group = group,
                customName = callingFile.name,
                containerName = virtualFile.parent?.name,
                iconPath = virtualFile.path,
            )
        }
    }
}
