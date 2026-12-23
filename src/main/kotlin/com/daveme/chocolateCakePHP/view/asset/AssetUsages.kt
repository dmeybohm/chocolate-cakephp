package com.daveme.chocolateCakePHP.view.asset

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.AssetKind
import com.daveme.chocolateCakePHP.cake.resolveAssetFiles
import com.daveme.chocolateCakePHP.cake.webrootOfFile
import com.daveme.chocolateCakePHP.view.assetusageindex.ASSET_USAGE_INDEX_KEY
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiManager
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.indexing.FileBasedIndex
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

/**
 * The string literals in asset helper calls that name [assetFile]: each call whose name goto
 * declaration resolves to the file. Needs a read action and smart mode.
 */
fun assetUsages(project: Project, settings: Settings, assetFile: VirtualFile): List<StringLiteralExpression> {
    webrootOfFile(settings, assetFile) ?: return emptyList()

    val psiManager = PsiManager.getInstance(project)
    val result = mutableListOf<StringLiteralExpression>()
    FileBasedIndex.getInstance().processValues(
        ASSET_USAGE_INDEX_KEY,
        assetFile.name,
        null,
        { callingFile, usages ->
            ProgressManager.checkCanceled()
            val psiFile = psiManager.findFile(callingFile) ?: return@processValues true
            for (usage in usages) {
                val literal = PsiTreeUtil.getParentOfType(
                    psiFile.findElementAt(usage.offset),
                    StringLiteralExpression::class.java,
                    false
                ) ?: continue
                if (literal.textRange.startOffset != usage.offset || !isAssetCallArgument(literal, usage.kind)) {
                    continue
                }
                val targets = resolveAssetFiles(project, settings, callingFile, usage.kind, literal.contents)
                if (assetFile in targets && literal !in result) {
                    result.add(literal)
                }
            }
            true
        },
        GlobalSearchScope.projectScope(project)
    )
    return result.sortedWith(compareBy({ it.containingFile.virtualFile.path }, { it.textOffset }))
}

private fun isAssetCallArgument(literal: StringLiteralExpression, kind: AssetKind): Boolean {
    if (!AssetMethodPatterns.stringForGotoDeclaration.accepts(literal) &&
        !AssetMethodPatterns.arrayForGotoDeclaration.accepts(literal)) {
        return false
    }
    val method = PsiTreeUtil.getParentOfType(literal, MethodReference::class.java) ?: return false
    return AssetKind.fromMethodName(method.name) == kind
}
