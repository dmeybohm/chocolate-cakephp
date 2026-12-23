package com.daveme.chocolateCakePHP.navigation

import com.daveme.chocolateCakePHP.CakeIcons
import com.intellij.navigation.GotoRelatedItem
import com.intellij.psi.PsiElement
import com.jetbrains.php.PhpIcons
import javax.swing.Icon

/**
 * A target of the Related Symbol popup whose text and icon are worked out beforehand, since the
 * popup reads them on the UI thread, where PSI may not be read.
 */
class CakeGotoRelatedItem(
    element: PsiElement,
    group: String,
    private val customName: String,
    private val containerName: String?,
    private val iconPath: String?
) : GotoRelatedItem(element, group) {

    override fun getCustomName(): String = customName

    override fun getCustomContainerName(): String? = containerName

    override fun getCustomIcon(): Icon {
        return if (iconPath == null) {
            PhpIcons.FUNCTION
        } else if (iconPath.contains("/Controller/")) {
            CakeIcons.LOGO_SVG
        } else {
            PhpIcons.PHP_FILE
        }
    }
}
