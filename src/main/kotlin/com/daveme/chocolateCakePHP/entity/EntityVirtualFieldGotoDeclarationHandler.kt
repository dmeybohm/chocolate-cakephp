package com.daveme.chocolateCakePHP.entity

import com.daveme.chocolateCakePHP.core.Settings
import com.intellij.codeInsight.navigation.actions.GotoDeclarationHandler
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.DumbService
import com.intellij.psi.PsiElement
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.FieldReference

/**
 * Goes from a field an entity does not declare, such as `$user->full_name`, to its accessors, such as
 * `_getFullName()`, or to the class of the association it reads.
 */
class EntityVirtualFieldGotoDeclarationHandler : GotoDeclarationHandler {

    override fun getGotoDeclarationTargets(psiElement: PsiElement?, i: Int, editor: Editor): Array<PsiElement>? {
        val fieldReference = psiElement?.parent as? FieldReference ?: return PsiElement.EMPTY_ARRAY
        val fieldName = fieldReference.name ?: return PsiElement.EMPTY_ARRAY
        val project = fieldReference.project
        val settings = Settings.getInstance(project)
        if (!settings.enabled || !settings.cakeThreeOrLaterEnabled || DumbService.getInstance(project).isDumb) {
            return PsiElement.EMPTY_ARRAY
        }
        val phpIndex = PhpIndex.getInstance(project)
        val targets: List<PsiElement> = EntityAccessors.entitiesOfReceiver(phpIndex, fieldReference)
            .filter { it.findFieldByName(fieldName, false) == null }
            .flatMap { entity ->
                val table = EntityAccessors.tableOf(project, entity)
                val accessors = listOfNotNull(table.getter(entity, fieldName), table.setter(entity, fieldName))
                val association = associationPropertiesOf(project, phpIndex, entity)[fieldName]
                    ?.takeIf { table.getter(entity, fieldName) == null }
                accessors + association?.targets(phpIndex).orEmpty()
            }
        return targets.toTypedArray()
    }
}
