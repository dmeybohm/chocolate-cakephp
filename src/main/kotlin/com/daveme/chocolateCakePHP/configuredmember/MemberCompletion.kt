package com.daveme.chocolateCakePHP.configuredmember

import com.daveme.chocolateCakePHP.completion.hasFieldAlready
import com.intellij.codeInsight.completion.CompletionResultSet
import com.intellij.codeInsight.lookup.LookupElementBuilder
import com.jetbrains.php.PhpIcons
import com.jetbrains.php.lang.psi.elements.PhpClass

/**
 * Offers a field for each of [members], unless one of [containingClasses] declares it already.
 */
fun CompletionResultSet.completeFromLoadedMembers(
    members: Map<String, MemberTypeResult>,
    containingClasses: List<PhpClass> = arrayListOf(),
) {
    for ((alias, member) in members) {
        if (hasFieldAlready(containingClasses, alias)) {
            continue
        }
        val lookupElement = LookupElementBuilder.create(alias)
                .withIcon(PhpIcons.FIELD)
                .withTypeText(member.classFqns.joinToString("|") { it.removePrefix("\\") })
        this.addElement(lookupElement)
    }
}
