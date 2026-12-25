package com.daveme.chocolateCakePHP.asset

import com.daveme.chocolateCakePHP.cake.appRootDirectoryFromViewFile
import com.daveme.chocolateCakePHP.core.PluginConfig
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.effectivePluginName
import com.daveme.chocolateCakePHP.core.findRelativeFile
import com.intellij.codeInsight.completion.CompletionContributor
import com.intellij.codeInsight.completion.CompletionParameters
import com.intellij.codeInsight.completion.CompletionProvider
import com.intellij.codeInsight.completion.CompletionResultSet
import com.intellij.codeInsight.completion.CompletionType
import com.intellij.codeInsight.lookup.LookupElementBuilder
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.ProcessingContext
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.ParameterList
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

/**
 * Completes the asset names in calls such as `$this->Html->css('movie')`, from the app's webroot and from
 * those of its plugins and themes.
 */
class AssetCompletionContributor : CompletionContributor() {
    init {
        // $this->Html->css('movie')
        extend(
            CompletionType.BASIC,
            AssetMethodPatterns.stringForCompletion,
            AssetCompletionProvider()
        )

        // $this->Html->css(['movie', 'forms'])
        extend(
            CompletionType.BASIC,
            AssetMethodPatterns.arrayForCompletion,
            AssetCompletionProvider()
        )
    }

    class AssetCompletionProvider : CompletionProvider<CompletionParameters>() {
        override fun addCompletions(
            completionParameters: CompletionParameters,
            context: ProcessingContext,
            result: CompletionResultSet
        ) {
            val position = completionParameters.position
            val project = position.project
            val settings = Settings.getInstance(project)

            if (!settings.enabled) {
                return
            }

            val method = PsiTreeUtil.getParentOfType(position, MethodReference::class.java) ?: return
            val methodName = method.name ?: return

            val stringLiteral = PsiTreeUtil.getParentOfType(position, StringLiteralExpression::class.java) ?: return

            val parameterList = PsiTreeUtil.getParentOfType(stringLiteral, ParameterList::class.java) ?: return

            val parameters = parameterList.parameters
            val paramIndex = parameters.indexOfFirst { param ->
                PsiTreeUtil.isAncestor(param, stringLiteral, false)
            }

            if (paramIndex != 0) {
                return
            }

            val virtualFile = completionParameters.originalFile.virtualFile ?: return
            val kind = AssetKind.fromMethodName(methodName) ?: return

            val appDirectory = appWebrootOfViewFile(settings, virtualFile)?.findChild(kind.directory)
            if (appDirectory != null) {
                addFilesOf(appDirectory, kind, null, result)
            }

            // Plugin paths are relative to the app root:
            val appRoot = appRootDirectoryFromViewFile(settings, virtualFile) ?: return
            for (config in settings.pluginAndThemeConfigs) {
                val path = "${config.pluginPath}/${config.assetPath}/${kind.directory}"
                val pluginDirectory = findRelativeFile(appRoot, path) ?: continue
                // A theme has no plugin name, and its assets are named without a prefix:
                val pluginName = (config as? PluginConfig)?.effectivePluginName()?.ifEmpty { null }
                addFilesOf(pluginDirectory, kind, pluginName, result)
            }
        }

        // The files of [directory] as assets of [kind], each prefixed with [pluginName] unless it is null:
        private fun addFilesOf(
            directory: VirtualFile,
            kind: AssetKind,
            pluginName: String?,
            result: CompletionResultSet
        ) {
            for (file in directory.children) {
                if (file.isDirectory || file.name.startsWith(".")) {
                    continue
                }
                val baseName = file.name.removeSuffix(kind.extension)
                val displayName = if (pluginName != null) "$pluginName.$baseName" else baseName
                result.addElement(
                    LookupElementBuilder.create(displayName as Any)
                        .withIcon(file.fileType.icon)
                        .withTypeText(file.name)
                        .withTailText(if (pluginName != null) " (plugin)" else null, true)
                )
            }
        }
    }
}
