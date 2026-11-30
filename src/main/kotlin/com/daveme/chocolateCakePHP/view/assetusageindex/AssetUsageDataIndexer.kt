package com.daveme.chocolateCakePHP.view.assetusageindex

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.AssetKind
import com.daveme.chocolateCakePHP.cake.assetFileNameCandidates
import com.daveme.chocolateCakePHP.isArrayCreationExpression
import com.daveme.chocolateCakePHP.isArrayValue
import com.daveme.chocolateCakePHP.isFieldReference
import com.daveme.chocolateCakePHP.isMethodReference
import com.daveme.chocolateCakePHP.isParameterList
import com.daveme.chocolateCakePHP.isString
import com.daveme.chocolateCakePHP.isVariable
import com.daveme.chocolateCakePHP.parameterNodes
import com.intellij.lang.ASTNode
import com.intellij.psi.impl.source.tree.LeafElement
import com.intellij.util.indexing.DataIndexer
import com.intellij.util.indexing.FileContent
import com.jetbrains.php.lang.lexer.PhpTokenTypes

/**
 * Records `$this->Helper->css()`, `script()` and `image()` calls, matching the receiver shape
 * of `AssetMethodPatterns`.
 */
object AssetUsageDataIndexer : DataIndexer<String, List<AssetUsageData>, FileContent> {

    override fun map(inputData: FileContent): Map<String, List<AssetUsageData>> {
        if (!Settings.getInstance(inputData.project).enabled) {
            return emptyMap()
        }
        val rootNode = inputData.psiFile.node ?: return emptyMap()
        val result = HashMap<String, MutableList<AssetUsageData>>()
        visit(rootNode, result)
        return result
    }

    private fun visit(node: ASTNode, result: HashMap<String, MutableList<AssetUsageData>>) {
        if (node.isMethodReference()) {
            recordCall(node, result)
        }
        var child = node.firstChildNode
        while (child != null) {
            visit(child, result)
            child = child.treeNext
        }
    }

    private fun recordCall(node: ASTNode, result: HashMap<String, MutableList<AssetUsageData>>) {
        val receiver = node.firstChildNode ?: return
        if (!receiver.isFieldReference() || !isThisVariable(receiver.firstChildNode)) {
            return
        }
        var kind: AssetKind? = null
        var firstParameter: ASTNode? = null
        var child = receiver.treeNext
        while (child != null) {
            when {
                child.elementType == PhpTokenTypes.IDENTIFIER -> kind = AssetKind.fromMethodName(child.text)
                child.isParameterList() -> firstParameter = child.parameterNodes().firstOrNull()
            }
            child = child.treeNext
        }
        if (kind == null || firstParameter == null) {
            return
        }
        for (stringNode in literalStrings(firstParameter)) {
            val name = plainStringValue(stringNode) ?: continue
            val usage = AssetUsageData(kind, stringNode.startOffset)
            for (key in assetFileNameCandidates(kind, name)) {
                result.getOrPut(key) { mutableListOf() }.add(usage)
            }
        }
    }

    private fun isThisVariable(node: ASTNode?): Boolean =
        node != null && node.isVariable() && node.text == "\$this"

    private fun literalStrings(parameter: ASTNode): List<ASTNode> {
        if (parameter.isString()) {
            return listOf(parameter)
        }
        if (!parameter.isArrayCreationExpression()) {
            return emptyList()
        }
        val result = mutableListOf<ASTNode>()
        var child = parameter.firstChildNode
        while (child != null) {
            if (child.isArrayValue()) {
                child.firstChildNode?.takeIf { it.isString() }?.let { result.add(it) }
            }
            child = child.treeNext
        }
        return result
    }

    /**
     * The contents of a string with no interpolation, or null.
     */
    private fun plainStringValue(stringNode: ASTNode): String? {
        var child = stringNode.firstChildNode
        val text = StringBuilder()
        while (child != null) {
            if (child !is LeafElement) {
                return null
            }
            text.append(child.text)
            child = child.treeNext
        }
        val raw = text.toString()
        val unquoted = when {
            raw.length >= 2 && raw.startsWith("'") && raw.endsWith("'") -> raw.substring(1, raw.length - 1)
            raw.length >= 2 && raw.startsWith("\"") && raw.endsWith("\"") -> raw.substring(1, raw.length - 1)
            else -> return null
        }
        return unquoted.ifEmpty { null }
    }
}
