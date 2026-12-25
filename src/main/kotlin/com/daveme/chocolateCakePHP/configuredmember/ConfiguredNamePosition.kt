package com.daveme.chocolateCakePHP.configuredmember

import com.daveme.chocolateCakePHP.core.staticClassRefOrNull
import com.intellij.psi.PsiElement
import com.jetbrains.php.lang.psi.elements.ArrayCreationExpression
import com.jetbrains.php.lang.psi.elements.ArrayHashElement
import com.jetbrains.php.lang.psi.elements.ClassConstantReference
import com.jetbrains.php.lang.psi.elements.Field
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.ParameterList
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

/**
 * What a string literal in a configuring call or property array is.
 */
enum class ConfiguredNameRole {
    ENTRY_NAME,
    ALIAS_KEY,
    CLASS_NAME,
}

/**
 * The syntax that configures the member a string literal names.
 */
enum class ConfiguredNameSource {
    METHOD_CALL,
    VIEW_BUILDER,
    ADD_ASSOCIATIONS,
    BIND_MODEL,
    PROPERTY_ARRAY,
}

/**
 * A string literal that names a member to load, or the class to load it from, in a call or
 * property array that configures members.
 */
class ConfiguredNamePosition(
    val kind: MemberKind,
    val role: ConfiguredNameRole,
    val source: ConfiguredNameSource,
    val load: MemberLoad,
    val isInArray: Boolean,
    val listedNames: List<String>,
    val methodName: String? = null,
    val field: Field? = null,
)

/**
 * The configuring position of [literal], or null when it does not name a member to load.
 */
fun configuredNamePosition(literal: StringLiteralExpression): ConfiguredNamePosition? =
    sourceMethodPosition(literal) ?: arrayPosition(literal)

private fun sourceMethodPosition(literal: StringLiteralExpression): ConfiguredNamePosition? {
    val (arguments, role) = when (val parent = literal.parent) {
        is ParameterList ->
            parent.takeIf { it.parameters.firstOrNull() == literal }?.let { it to ConfiguredNameRole.ENTRY_NAME }
        else -> {
            val options = classNameOptions(literal) ?: return null
            (options.parent as? ParameterList)
                ?.takeIf { it.parameters.getOrNull(1) == options }
                ?.let { it to ConfiguredNameRole.CLASS_NAME }
        }
    } ?: return null

    val methodReference = arguments.parent as? MethodReference ?: return null
    val calledName = methodReference.name?.lowercase() ?: return null
    val (kind, source) = when {
        methodReference.classReference?.textMatches("\$this") == true ->
            (methodCallSources[calledName] ?: return null) to ConfiguredNameSource.METHOD_CALL
        isOnViewBuilder(methodReference) && calledName == ADD_HELPER_METHOD ->
            MemberKind.HELPER to ConfiguredNameSource.VIEW_BUILDER
        else -> return null
    }
    val takesOptions = calledName !in sourcesWithoutOptions
    if (!takesOptions && role != ConfiguredNameRole.ENTRY_NAME) {
        return null
    }
    val loadedName = (arguments.parameters.firstOrNull() as? StringLiteralExpression)?.contents
        ?: return null
    val className = (arguments.parameters.getOrNull(1) as? ArrayCreationExpression)
        ?.takeIf { takesOptions }
        ?.let { classNameOption(it) }
    return ConfiguredNamePosition(
        kind = kind,
        role = role,
        source = source,
        load = memberLoad(kind, loadedName, className, literal),
        isInArray = false,
        listedNames = emptyList(),
        methodName = calledName,
    )
}

/**
 * An entry of an array that lists members to load, and what a string literal in it is.
 */
private data class ListedEntry(
    val entries: ArrayCreationExpression,
    val entry: PsiElement,
    val role: ConfiguredNameRole,
)

private fun arrayPosition(literal: StringLiteralExpression): ConfiguredNamePosition? {
    val wrapper = literal.parent ?: return null
    val (entries, entry, role) = when (val container = wrapper.parent) {
        is ArrayCreationExpression -> ListedEntry(container, wrapper, ConfiguredNameRole.ENTRY_NAME)
        is ArrayHashElement -> when {
            container.key == literal ->
                ListedEntry(
                    container.parent as? ArrayCreationExpression ?: return null,
                    container,
                    ConfiguredNameRole.ALIAS_KEY,
                )
            else -> {
                val options = classNameOptions(literal) ?: return null
                val aliasEntry = options.parent?.parent as? ArrayHashElement ?: return null
                if (aliasEntry.value != options) {
                    return null
                }
                ListedEntry(
                    aliasEntry.parent as? ArrayCreationExpression ?: return null,
                    aliasEntry,
                    ConfiguredNameRole.CLASS_NAME,
                )
            }
        }
        else -> return null
    }
    val loadedName = entryName(entry) ?: return null
    val array = configuringArray(entries) ?: return null
    val className = ((entry as? ArrayHashElement)?.value as? ArrayCreationExpression)?.let { classNameOption(it) }
    return ConfiguredNamePosition(
        kind = array.kind,
        role = role,
        source = array.source,
        load = memberLoad(array.kind, loadedName, className, literal),
        isInArray = true,
        listedNames = entries.children.filter { it != entry }.mapNotNull { entryName(it) },
        methodName = array.methodName,
        field = array.field,
    )
}

private class ConfiguringArray(
    val kind: MemberKind,
    val source: ConfiguredNameSource,
    val methodName: String? = null,
    val field: Field? = null,
)

// What configures the members an array of entries lists, such as the `$helpers` property or
// the `hasMany` key of `$this->addAssociations()`.
private fun configuringArray(entries: ArrayCreationExpression): ConfiguringArray? {
    when (val parent = entries.parent) {
        is Field -> {
            val kind = propertyArraySources[parent.name] ?: return null
            return ConfiguringArray(kind, ConfiguredNameSource.PROPERTY_ARRAY, field = parent)
        }
        is ParameterList -> {
            val methodReference = parent.parent as? MethodReference ?: return null
            val calledName = methodReference.name?.lowercase()
            if (parent.parameters.firstOrNull() != entries || calledName !in viewBuilderHelperArrayMethods ||
                !isOnViewBuilder(methodReference)
            ) {
                return null
            }
            return ConfiguringArray(MemberKind.HELPER, ConfiguredNameSource.VIEW_BUILDER, calledName)
        }
    }
    val typeEntry = entries.parent?.parent as? ArrayHashElement ?: return null
    if (typeEntry.value != entries) {
        return null
    }
    val typeKey = (typeEntry.key as? StringLiteralExpression)?.contents ?: return null
    val byType = typeEntry.parent as? ArrayCreationExpression ?: return null
    val arguments = byType.parent as? ParameterList ?: return null
    val methodReference = arguments.parent as? MethodReference ?: return null
    if (arguments.parameters.firstOrNull() != byType || methodReference.classReference?.textMatches("\$this") != true) {
        return null
    }
    val calledName = methodReference.name?.lowercase()
    val (typeKeys, source) = when (calledName) {
        ADD_ASSOCIATIONS_METHOD -> associationTypeKeys to ConfiguredNameSource.ADD_ASSOCIATIONS
        BIND_MODEL_METHOD -> cakeTwoAssociationTypeKeys to ConfiguredNameSource.BIND_MODEL
        else -> return null
    }
    if (typeKeys.none { it.equals(typeKey, ignoreCase = true) }) {
        return null
    }
    return ConfiguringArray(MemberKind.ASSOCIATION, source, calledName)
}

// The name an entry of a configuring array loads: a plain string value, or the string key of
// an entry with options.
private fun entryName(entry: PsiElement): String? =
    when (entry) {
        is ArrayHashElement -> (entry.key as? StringLiteralExpression)?.contents
        else ->
            (entry.firstChild as? StringLiteralExpression)
                ?.takeIf { entry.parent is ArrayCreationExpression }
                ?.contents
    }

// The options array [literal] is the `className` value of.
private fun classNameOptions(literal: StringLiteralExpression): ArrayCreationExpression? {
    val hashElement = literal.parent?.parent as? ArrayHashElement ?: return null
    val key = hashElement.key as? StringLiteralExpression ?: return null
    if (key.contents != "className" || hashElement.value != literal) {
        return null
    }
    return hashElement.parent as? ArrayCreationExpression
}

private fun classNameOption(options: ArrayCreationExpression): String? =
    options.hashElements
        .firstOrNull { (it.key as? StringLiteralExpression)?.contents == "className" }
        ?.value
        ?.let {
            (it as? StringLiteralExpression)?.contents ?: (it as? ClassConstantReference)?.staticClassRefOrNull()
        }

// The builder's setters return it, so it can be any number of calls back in a chain:
private fun isOnViewBuilder(methodReference: MethodReference): Boolean {
    var receiver = methodReference.classReference as? MethodReference
    while (receiver != null) {
        if (receiver.classReference?.textMatches("\$this") == true) {
            return receiver.name.equals(VIEW_BUILDER_METHOD, ignoreCase = true)
        }
        receiver = receiver.classReference as? MethodReference
    }
    return false
}

private fun memberLoad(kind: MemberKind, loadedName: String, className: String?, literal: StringLiteralExpression) =
    MemberLoad(
        kind = kind,
        source = LoadSource.METHOD_CALL,
        alias = loadedName.substringAfterLast('.'),
        loadedName = loadedName,
        className = className,
        methodName = null,
        offset = literal.textOffset,
    )
