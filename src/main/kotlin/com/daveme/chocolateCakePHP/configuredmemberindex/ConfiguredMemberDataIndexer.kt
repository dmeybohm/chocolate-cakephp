package com.daveme.chocolateCakePHP.configuredmemberindex

import com.daveme.chocolateCakePHP.*
import com.daveme.chocolateCakePHP.view.viewvariableindex.ViewVariableArgumentParser
import com.intellij.lang.ASTNode
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.indexing.DataIndexer
import com.intellij.util.indexing.FileContent
import com.jetbrains.php.lang.lexer.PhpTokenTypes
import com.jetbrains.php.lang.parser.PhpElementTypes
import com.jetbrains.php.lang.psi.elements.ClassConstantReference
import com.jetbrains.php.lang.psi.elements.PhpClass

/**
 * Indexes the calls and property arrays that configure the dynamic properties of a class,
 * keyed by the FQN of the class they appear in.
 */
object ConfiguredMemberDataIndexer : DataIndexer<String, ClassConfiguration, FileContent> {

    private val textNeedles = listOf(
        "load", "addHelper", "belongsTo", "hasOne", "hasMany", "addAssociations", "helpers",
        "components", "uses", "bindModel", "Behavior", "actsAs",
    )

    override fun map(inputData: FileContent): Map<String, ClassConfiguration> {
        if (!Settings.getInstance(inputData.project).enabled) {
            return emptyMap()
        }
        val text = inputData.contentAsText
        if (textNeedles.none { text.contains(it, ignoreCase = true) }) {
            return emptyMap()
        }
        val loadsByClass = mutableMapOf<String, MutableList<MemberLoad>>()
        val declarationsByClass = mutableMapOf<String, MutableList<PropertyDeclaration>>()
        for (phpClass in PsiTreeUtil.findChildrenOfType(inputData.psiFile, PhpClass::class.java)) {
            val loads = mutableListOf<MemberLoad>()
            val declarations = mutableListOf<PropertyDeclaration>()
            readPropertyArrays(phpClass, loads, declarations)
            collectMethodCallLoads(phpClass.node, null, loads)
            if (loads.isNotEmpty() || declarations.isNotEmpty()) {
                loadsByClass.getOrPut(phpClass.fqn) { mutableListOf() } += loads
                declarationsByClass.getOrPut(phpClass.fqn) { mutableListOf() } += declarations
            }
        }
        return loadsByClass.mapValues { (fqn, loads) ->
            ClassConfiguration(loads, declarationsByClass[fqn].orEmpty())
        }
    }

    private fun readPropertyArrays(
        phpClass: PhpClass,
        out: MutableList<MemberLoad>,
        declarations: MutableList<PropertyDeclaration>
    ) {
        for ((fieldName, kind) in propertyArraySources) {
            val field = phpClass.findOwnFieldByName(fieldName, false) ?: continue
            val defaultValue = field.defaultValue?.node
            val value = declaredValue(defaultValue)
            val reader = LoadReader(kind, LoadSource.PROPERTY_ARRAY, null, fieldName, out, associationTypes[fieldName.lowercase()])
            val isComplete = when {
                defaultValue == null -> true
                value == DeclaredValue.ARRAY -> reader.readArray(defaultValue)
                value == DeclaredValue.STRING && kind == MemberKind.ASSOCIATION ->
                    reader.readCommaSeparated(defaultValue)
                value == DeclaredValue.STRING || value == DeclaredValue.OTHER -> false
                else -> true
            }
            declarations += PropertyDeclaration(
                property = fieldName,
                kind = kind,
                value = value,
                isComplete = isComplete,
                offset = (defaultValue ?: field.node).startOffset,
            )
        }
    }

    private fun declaredValue(node: ASTNode?): DeclaredValue {
        if (node == null) {
            return DeclaredValue.NULL
        }
        if (node.isArrayCreationExpression()) {
            return DeclaredValue.ARRAY
        }
        if (node.isString()) {
            return if (node.stringLiteralValue() != null) DeclaredValue.STRING else DeclaredValue.OTHER
        }
        if (node.elementType == PhpElementTypes.CONSTANT_REF) {
            return when (node.text.lowercase()) {
                "true" -> DeclaredValue.TRUE
                "false" -> DeclaredValue.FALSE
                "null" -> DeclaredValue.NULL
                else -> DeclaredValue.OTHER
            }
        }
        return DeclaredValue.OTHER
    }

    private fun collectMethodCallLoads(node: ASTNode, methodName: String?, out: MutableList<MemberLoad>) {
        var child = node.firstChildNode
        while (child != null) {
            when {
                // Nested classes get their own key:
                child.isClass() -> {}
                child.isClassMethod() -> collectMethodCallLoads(child, declaredMethodName(child), out)
                else -> {
                    val call = child.readMethodCall()
                    if (call != null) {
                        readMethodCall(call, methodName, out)
                    }
                    collectMethodCallLoads(child, methodName, out)
                }
            }
            child = child.treeNext
        }
    }

    private fun declaredMethodName(methodNode: ASTNode): String? =
        methodNode.findChildByType(PhpTokenTypes.IDENTIFIER)?.text

    private fun readMethodCall(call: MethodCallParts, methodName: String?, out: MutableList<MemberLoad>) {
        if (isOnViewBuilder(call)) {
            readViewBuilderHelpers(call, methodName, out)
            return
        }
        val receiver = call.node.firstChildNode
        if (receiver?.thisFieldName() == BEHAVIORS_PROPERTY) {
            readBehaviorsLoad(call, methodName, out)
            return
        }
        val viaTable = receiver?.isBehaviorTable() == true
        if (call.receiverName != "this" && !viaTable) {
            return
        }
        val calledName = call.methodName?.lowercase() ?: return
        val firstParam = call.parameters.getOrNull(0) ?: return
        if (calledName == ADD_ASSOCIATIONS_METHOD) {
            readAssociationsByType(firstParam, associationTypeKeys, LoadSource.METHOD_CALL, methodName, out, viaTable)
            return
        }
        if (viaTable) {
            val associationType = associationTypes[calledName] ?: return
            val loadedName = literalString(firstParam) ?: return
            out += LoadReader(MemberKind.ASSOCIATION, LoadSource.METHOD_CALL, methodName, null, out, associationType, viaTable = true)
                .memberLoad(loadedName, call.parameters.getOrNull(1), firstParam.startOffset, associationType)
            return
        }
        if (calledName == BIND_MODEL_METHOD) {
            readAssociationsByType(firstParam, cakeTwoAssociationTypeKeys, LoadSource.BIND_MODEL, methodName, out)
            return
        }
        if (calledName == ADD_BEHAVIORS_METHOD) {
            if (firstParam.isArrayCreationExpression()) {
                LoadReader(MemberKind.BEHAVIOR, LoadSource.METHOD_CALL, methodName, null, out, associationType = null)
                    .readArray(firstParam)
            }
            return
        }
        val kind = methodCallSources[calledName] ?: return
        val loadedName = literalString(firstParam) ?: return
        val options = if (calledName in sourcesWithoutOptions) null else call.parameters.getOrNull(1)
        val associationType = associationTypes[calledName]
        out += LoadReader(kind, LoadSource.METHOD_CALL, methodName, null, out, associationType)
            .memberLoad(loadedName, options, firstParam.startOffset, associationType)
    }

    // CakePHP 2's `$this->Behaviors->load('Name', $config)`:
    private fun readBehaviorsLoad(call: MethodCallParts, methodName: String?, out: MutableList<MemberLoad>) {
        if (!call.methodName.equals(BEHAVIORS_LOAD_METHOD, ignoreCase = true)) {
            return
        }
        val firstParam = call.parameters.getOrNull(0) ?: return
        val loadedName = literalString(firstParam) ?: return
        out += LoadReader(MemberKind.BEHAVIOR, LoadSource.METHOD_CALL, methodName, null, out, associationType = null, isCakeTwo = true)
            .memberLoad(loadedName, call.parameters.getOrNull(1), firstParam.startOffset, associationType = null)
    }

    // The name of a `$this->name` field reference.
    private fun ASTNode.thisFieldName(): String? {
        if (!isFieldReference()) {
            return null
        }
        var isThis = false
        var name: String? = null
        var child = firstChildNode
        while (child != null) {
            when {
                child.isVariable() -> isThis = child.text == "\$this"
                child.elementType == PhpTokenTypes.IDENTIFIER -> name = child.text
            }
            child = child.treeNext
        }
        return name.takeIf { isThis }
    }

    // A behavior's table: `$this->_table`, `$this->table()` or `$this->getTable()`.
    private fun ASTNode.isBehaviorTable(): Boolean {
        if (thisFieldName() == BEHAVIOR_TABLE_PROPERTY) {
            return true
        }
        val call = readMethodCall() ?: return false
        return call.receiverName == "this" && call.parameters.isEmpty() &&
                call.methodName?.lowercase() in behaviorTableMethods
    }

    // The builder's setters return it, so it can be any number of calls back in a chain:
    private fun isOnViewBuilder(call: MethodCallParts): Boolean {
        var receiver = call.node.firstChildNode?.readMethodCall()
        while (receiver != null) {
            if (receiver.receiverName == "this") {
                return receiver.methodName.equals(VIEW_BUILDER_METHOD, ignoreCase = true)
            }
            receiver = receiver.node.firstChildNode?.readMethodCall()
        }
        return false
    }

    private fun readViewBuilderHelpers(call: MethodCallParts, methodName: String?, out: MutableList<MemberLoad>) {
        val calledName = call.methodName?.lowercase() ?: return
        val firstParam = call.parameters.getOrNull(0) ?: return
        val reader = LoadReader(MemberKind.HELPER, LoadSource.METHOD_CALL, methodName, null, out, associationType = null)
        if (calledName == ADD_HELPER_METHOD) {
            val loadedName = literalString(firstParam) ?: return
            out += reader.memberLoad(loadedName, call.parameters.getOrNull(1), firstParam.startOffset, associationType = null)
        } else if (calledName in viewBuilderHelperArrayMethods && firstParam.isArrayCreationExpression()) {
            reader.readArray(firstParam)
        }
    }

    /**
     * Reads associations keyed by their type, such as `['hasMany' => ['Comments']]`.
     */
    private fun readAssociationsByType(
        arrayNode: ASTNode,
        typeKeys: Set<String>,
        source: LoadSource,
        methodName: String?,
        out: MutableList<MemberLoad>,
        viaTable: Boolean = false,
    ) {
        if (!arrayNode.isArrayCreationExpression()) {
            return
        }
        var child = arrayNode.firstChildNode
        while (child != null) {
            if (child.isHashArrayElement()) {
                val key = ViewVariableArgumentParser.hashElementKey(child)
                val value = ViewVariableArgumentParser.hashElementValueNode(child)
                val typeKey = typeKeys.firstOrNull { it.equals(key, ignoreCase = true) }
                if (typeKey != null && value != null && value.isArrayCreationExpression()) {
                    // bindModel() adds to the model's association property of the same name:
                    val property = if (source == LoadSource.BIND_MODEL) typeKey else null
                    LoadReader(MemberKind.ASSOCIATION, source, methodName, property, out, associationTypes[typeKey.lowercase()], viaTable)
                        .readArray(value)
                }
            }
            child = child.treeNext
        }
    }

    /**
     * Reads the loads of one configuring property or method call into [out].
     */
    private class LoadReader(
        val kind: MemberKind,
        val source: LoadSource,
        val methodName: String?,
        val property: String?,
        val out: MutableList<MemberLoad>,
        val associationType: AssociationType?,
        val viaTable: Boolean = false,
        val isCakeTwo: Boolean = false,
    ) {

        /**
         * Reads an array of loads such as `['Html', 'Fmt' => ['className' => 'MovieFormatter']]`:
         * a string value is a plain load, a string key with an array value is a load with
         * options. Returns whether every entry could be read.
         */
        fun readArray(arrayNode: ASTNode): Boolean {
            var isComplete = true
            var child = arrayNode.firstChildNode
            while (child != null) {
                if (child.isArrayValue()) {
                    val loadedName = child.firstChildNode?.let { literalString(it) }
                    if (loadedName != null) {
                        out += memberLoad(loadedName, null, child.startOffset, associationType)
                    } else {
                        isComplete = false
                    }
                } else if (child.isHashArrayElement()) {
                    val loadedName = ViewVariableArgumentParser.hashElementKey(child)
                    val options = ViewVariableArgumentParser.hashElementValueNode(child)
                    if (loadedName != null && loadedName.isNotEmpty() &&
                        options != null && options.isArrayCreationExpression()
                    ) {
                        out += memberLoad(loadedName, options, child.startOffset, associationType)
                        if (property == HABTM_PROPERTY && !readJoinModel(options)) {
                            isComplete = false
                        }
                    } else {
                        isComplete = false
                    }
                }
                child = child.treeNext
            }
            return isComplete
        }

        /**
         * Reads a comma-separated string of plain loads, such as `'User, Category'`.
         */
        fun readCommaSeparated(stringNode: ASTNode): Boolean {
            val value = stringNode.stringLiteralValue() ?: return false
            value.split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .forEach { out += memberLoad(it, null, stringNode.startOffset, associationType) }
            return true
        }

        // The join model a `with` option names is lazy-loaded as a property too:
        private fun readJoinModel(options: ASTNode): Boolean {
            val with = optionValue(options, "with") ?: return true
            val loadedName = literalString(with)
                ?: firstStringKey(with)
                ?: return false
            // A model reachable as a property, not an association of its own:
            out += memberLoad(loadedName, null, with.startOffset, associationType = null)
            return true
        }

        private fun firstStringKey(arrayNode: ASTNode): String? {
            if (!arrayNode.isArrayCreationExpression()) {
                return null
            }
            var child = arrayNode.firstChildNode
            while (child != null) {
                if (child.isHashArrayElement()) {
                    return ViewVariableArgumentParser.hashElementKey(child)?.takeIf { it.isNotEmpty() }
                }
                if (child.isArrayValue()) {
                    return null
                }
                child = child.treeNext
            }
            return null
        }

        fun memberLoad(
            loadedName: String,
            options: ASTNode?,
            offset: Int,
            associationType: AssociationType?
        ): MemberLoad {
            val classNameNode = options?.let { optionValue(it, "className") }
            // A string is kept as written; it is not necessarily an FQN.
            val className = classNameNode?.let {
                literalString(it) ?: (it.psi as? ClassConstantReference)?.getStaticClassRefOrNull()
            }
            // CakePHP 2 has no such option; its associations come from property arrays and bindModel():
            val propertyNameNode = options
                ?.takeIf { associationType != null && source == LoadSource.METHOD_CALL }
                ?.let { optionValue(it, "propertyName") }
            val propertyName = propertyNameNode?.let { literalString(it) }
            val isBehavior = kind == MemberKind.BEHAVIOR
            // With a className option the first argument is the alias whole, except that
            // CakePHP 5 splits one equal to the className. $actsAs is CakePHP 2's own:
            val isWholeAlias = isBehavior && classNameNode != null &&
                    (className != loadedName || isCakeTwo || source == LoadSource.PROPERTY_ARRAY)
            val methodAliases = options?.takeIf { isBehavior }?.let { AliasOption.read(it, "implementedMethods") }
            val finderAliases = options?.takeIf { isBehavior }?.let { AliasOption.read(it, "implementedFinders") }
            return MemberLoad(
                kind = kind,
                source = source,
                alias = if (isWholeAlias) loadedName else loadedName.substringAfterLast('.'),
                loadedName = loadedName,
                className = className,
                methodName = methodName,
                offset = offset,
                property = property,
                hasUnreadClassName = classNameNode != null && className == null,
                associationType = associationType,
                propertyName = propertyName,
                hasUnreadPropertyName = propertyNameNode != null && propertyName == null,
                methodAliases = methodAliases?.aliases,
                hasUnreadMethodAliases = methodAliases?.isUnread == true,
                finderAliases = finderAliases?.aliases,
                hasUnreadFinderAliases = finderAliases?.isUnread == true,
                viaTable = viaTable,
            )
        }
    }
}

/**
 * A behavior's `implementedMethods` or `implementedFinders` option: a map of alias to method
 * name, or unread when it is present but not a literal map.
 */
private class AliasOption(val aliases: Map<String, String>?, val isUnread: Boolean) {
    companion object {
        fun read(options: ASTNode, key: String): AliasOption? {
            val value = optionValue(options, key) ?: return null
            return aliasMap(value)?.let { AliasOption(it, false) } ?: AliasOption(null, true)
        }

        private fun aliasMap(arrayNode: ASTNode): Map<String, String>? {
            if (!arrayNode.isArrayCreationExpression()) {
                return null
            }
            val result = linkedMapOf<String, String>()
            var child = arrayNode.firstChildNode
            while (child != null) {
                when {
                    child.isHashArrayElement() -> {
                        val alias = ViewVariableArgumentParser.hashElementKey(child)?.takeIf { it.isNotEmpty() }
                        val method = ViewVariableArgumentParser.hashElementValueNode(child)?.let { literalString(it) }
                        if (alias == null || method == null) {
                            return null
                        }
                        result[alias] = method
                    }
                    child.isArrayValue() -> return null
                }
                child = child.treeNext
            }
            return result
        }
    }
}

private fun optionValue(options: ASTNode, key: String): ASTNode? {
    if (!options.isArrayCreationExpression()) {
        return null
    }
    var child = options.firstChildNode
    while (child != null) {
        if (child.isHashArrayElement() && ViewVariableArgumentParser.hashElementKey(child) == key) {
            return ViewVariableArgumentParser.hashElementValueNode(child)
        }
        child = child.treeNext
    }
    return null
}

private fun literalString(node: ASTNode): String? =
    if (node.isString()) node.stringLiteralValue()?.takeIf { it.isNotEmpty() } else null
