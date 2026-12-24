package com.daveme.chocolateCakePHP.view.asset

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
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.ProcessingContext
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.ParameterList
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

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
            val subdirectory = kind.directory
            val extension = kind.extension
            val stripExtension = extension.isNotEmpty()

            val assetSubdir = appWebrootOfViewFile(project, settings, virtualFile)?.findChild(subdirectory)
            if (assetSubdir != null) {
                for (file in assetSubdir.children) {
                    if (!file.isDirectory && !file.name.startsWith(".")) {
                        val displayName = if (stripExtension && file.name.endsWith(extension)) {
                            file.name.substring(0, file.name.length - extension.length)
                        } else {
                            file.name
                        }

                        val lookupElement = LookupElementBuilder.create(displayName as Any)
                            .withIcon(file.fileType.icon)
                            .withTypeText(file.name)

                        result.addElement(lookupElement)
                    }
                }
            }

            // Plugin paths are relative to the app root:
            val appRoot = appRootDirectoryFromViewFile(project, settings, virtualFile)
            if (appRoot != null) {
                for (config in settings.pluginAndThemeConfigs) {
                    val pluginWebrootPath = "${config.pluginPath}/${config.assetPath}/$subdirectory"
                    val pluginWebroot = findRelativeFile(appRoot, pluginWebrootPath)
                    if (pluginWebroot != null) {
                        val pluginName = when (config) {
                            is PluginConfig -> config.effectivePluginName().ifEmpty { null }
                            else -> null
                        }

                        for (file in pluginWebroot.children) {
                            if (!file.isDirectory && !file.name.startsWith(".")) {
                                val baseName = if (stripExtension && file.name.endsWith(extension)) {
                                    file.name.substring(0, file.name.length - extension.length)
                                } else {
                                    file.name
                                }

                                // A theme has no plugin name, and its assets are named without a prefix:
                                val displayName = if (pluginName != null) {
                                    "$pluginName.$baseName"
                                } else {
                                    baseName
                                }

                                val lookupElement = LookupElementBuilder.create(displayName as Any)
                                    .withIcon(file.fileType.icon)
                                    .withTypeText(file.name)
                                    .withTailText(if (pluginName != null) " (plugin)" else null, true)

                                result.addElement(lookupElement)
                            }
                        }
                    }
                }
            }
        }

    }
}
