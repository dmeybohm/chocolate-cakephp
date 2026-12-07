package com.daveme.chocolateCakePHP.controller

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.componentFieldClassesFromFieldName
import com.daveme.chocolateCakePHP.configuredmemberindex.ADD_HELPER_METHOD
import com.daveme.chocolateCakePHP.configuredmemberindex.ConfiguredMemberService
import com.daveme.chocolateCakePHP.configuredmemberindex.LoadSource
import com.daveme.chocolateCakePHP.configuredmemberindex.MemberKind
import com.daveme.chocolateCakePHP.configuredmemberindex.MemberLoad
import com.daveme.chocolateCakePHP.configuredmemberindex.methodCallSources
import com.daveme.chocolateCakePHP.configuredmemberindex.propertyArraySources
import com.daveme.chocolateCakePHP.configuredmemberindex.sourcesWithoutOptions
import com.daveme.chocolateCakePHP.configuredmemberindex.VIEW_BUILDER_METHOD
import com.daveme.chocolateCakePHP.configuredmemberindex.viewBuilderHelperArrayMethods
import com.daveme.chocolateCakePHP.findParentWithClass
import com.daveme.chocolateCakePHP.getStaticClassRefOrNull
import com.daveme.chocolateCakePHP.viewHelperClassesFromFieldName
import com.intellij.codeInsight.navigation.actions.GotoDeclarationHandler
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.DumbService
import com.intellij.patterns.PlatformPatterns
import com.intellij.psi.PsiElement
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.PhpLanguage
import com.jetbrains.php.lang.psi.elements.ArrayCreationExpression
import com.jetbrains.php.lang.psi.elements.ArrayHashElement
import com.jetbrains.php.lang.psi.elements.ClassConstantReference
import com.jetbrains.php.lang.psi.elements.Field
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.ParameterList
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

class ControllerComponentsGotoDeclarationHandler : GotoDeclarationHandler {

    override fun getGotoDeclarationTargets(psiElement: PsiElement?, i: Int, editor: Editor): Array<PsiElement>? {
        if (psiElement == null) {
            return PsiElement.EMPTY_ARRAY
        }
        if (DumbService.getInstance(psiElement.project).isDumb) {
            return PsiElement.EMPTY_ARRAY
        }
        val settings = Settings.getInstance(psiElement.project)
        if (!settings.enabled) {
            return PsiElement.EMPTY_ARRAY
        }
        if (!PlatformPatterns
                .psiElement(StringLiteralExpression::class.java)
                .withLanguage(PhpLanguage.INSTANCE)
                .accepts(psiElement.context)
        ) {
            return PsiElement.EMPTY_ARRAY
        }
        val literal = psiElement.context as StringLiteralExpression
        val load = sourceMethodLoad(literal) ?: viewBuilderArrayLoad(literal)
        if (load != null) {
            return ConfiguredMemberService.loadClasses(psiElement.project, load).toTypedArray()
        }

        val field = findParentWithClass(psiElement, Field::class.java) as Field? ?: return PsiElement.EMPTY_ARRAY
        val configured = propertyArrayTargets(field, literal)
        if (configured != null) {
            return configured
        }

        val phpIndex = PhpIndex.getInstance(psiElement.project)

        // PhpStorm already has completion based on strings that contain class names, so
        // we only need to check for the components and helpers properties:
        return when {
            field.textMatches("\$components") ->
                phpIndex.componentFieldClassesFromFieldName(settings, psiElement.text).toTypedArray()

            field.textMatches("\$helpers") ->
                phpIndex.viewHelperClassesFromFieldName(settings, psiElement.text).toTypedArray()

            else ->
                PsiElement.EMPTY_ARRAY
        }
    }

    // The classes the configuring property array entry a literal names loads, resolved against
    // the declaring class, when the literal is the entry's name or its `className` option.
    private fun propertyArrayTargets(field: Field, literal: StringLiteralExpression): Array<PsiElement>? {
        val kind = propertyArraySources[field.name]?.takeIf { it != MemberKind.ASSOCIATION } ?: return null
        val array = field.defaultValue as? ArrayCreationExpression ?: return null
        val loadedName = propertyArrayEntryName(array, literal) ?: return null
        val phpClass = field.containingClass ?: return null
        return ConfiguredMemberService.memberType(
            literal.project,
            listOf(phpClass.fqn),
            setOf(kind),
            loadedName.substringAfterLast('.')
        )?.classes?.takeIf { it.isNotEmpty() }?.toTypedArray()
    }

    private fun propertyArrayEntryName(array: ArrayCreationExpression, literal: StringLiteralExpression): String? {
        val entry = arrayEntry(array, literal) ?: return null
        if (entry !is ArrayHashElement) {
            return literal.contents.takeIf { entry.firstChild == literal }
        }
        val key = entry.key as? StringLiteralExpression ?: return null
        if (key == literal) {
            return key.contents
        }
        val isClassNameOption = (entry.value as? ArrayCreationExpression)?.hashElements?.any {
            (it.key as? StringLiteralExpression)?.contents == "className" && it.value == literal
        } ?: false
        return key.contents.takeIf { isClassNameOption }
    }

    private fun arrayEntry(array: ArrayCreationExpression, literal: StringLiteralExpression): PsiElement? {
        var entry: PsiElement = literal
        while (entry.parent != array) {
            entry = entry.parent ?: return null
        }
        return entry
    }

    // The load for a literal in the array of a view builder method such as
    // `$this->viewBuilder()->addHelpers(['Name' => [...]])`, when the literal is an entry's
    // name or its `className` option.
    private fun viewBuilderArrayLoad(literal: StringLiteralExpression): MemberLoad? {
        var array = findParentWithClass(literal, ArrayCreationExpression::class.java) as? ArrayCreationExpression
        while (array != null && array.parent !is ParameterList) {
            array = findParentWithClass(array, ArrayCreationExpression::class.java) as? ArrayCreationExpression
        }
        val arguments = array?.parent as? ParameterList ?: return null
        if (arguments.parameters.firstOrNull() != array) {
            return null
        }
        val methodReference = arguments.parent as? MethodReference ?: return null
        if (methodReference.name?.lowercase() !in viewBuilderHelperArrayMethods || !isOnViewBuilder(methodReference)) {
            return null
        }
        val loadedName = propertyArrayEntryName(array, literal) ?: return null
        val options = (arrayEntry(array, literal) as? ArrayHashElement)?.value as? ArrayCreationExpression
        return MemberLoad(
            kind = MemberKind.HELPER,
            source = LoadSource.METHOD_CALL,
            alias = loadedName.substringAfterLast('.'),
            loadedName = loadedName,
            className = options?.let { classNameOption(it) },
            methodName = null,
            offset = literal.textOffset,
        )
    }

    private fun classNameOption(options: ArrayCreationExpression): String? =
        options.hashElements
            .firstOrNull { (it.key as? StringLiteralExpression)?.contents == "className" }
            ?.value
            ?.let { (it as? StringLiteralExpression)?.contents ?: (it as? ClassConstantReference)?.getStaticClassRefOrNull() }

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

    // The load for a literal that is the first argument of a source method such as
    // `$this->loadComponent('Name', [...])`, or the value of its `className` option.
    private fun sourceMethodLoad(literal: StringLiteralExpression): MemberLoad? {
        val arguments = when (val parent = literal.parent) {
            is ParameterList -> parent.takeIf { it.parameters.firstOrNull() == literal }
            else -> {
                val hashElement = parent?.parent as? ArrayHashElement ?: return null
                val key = hashElement.key as? StringLiteralExpression ?: return null
                if (key.contents != "className" || hashElement.value != literal) {
                    return null
                }
                val options = hashElement.parent as? ArrayCreationExpression ?: return null
                (options.parent as? ParameterList)?.takeIf { it.parameters.getOrNull(1) == options }
            }
        } ?: return null

        val methodReference = arguments.parent as? MethodReference ?: return null
        val calledName = methodReference.name?.lowercase()
        val kind = when {
            methodReference.classReference?.textMatches("\$this") == true -> methodCallSources[calledName]
            isOnViewBuilder(methodReference) -> MemberKind.HELPER.takeIf { calledName == ADD_HELPER_METHOD }
            else -> null
        } ?: return null
        val takesOptions = calledName !in sourcesWithoutOptions
        if (!takesOptions && arguments.parameters.firstOrNull() != literal) {
            return null
        }
        val loadedName = (arguments.parameters.firstOrNull() as? StringLiteralExpression)?.contents
            ?: return null
        val className = (arguments.parameters.getOrNull(1) as? ArrayCreationExpression)
            ?.takeIf { takesOptions }
            ?.let { classNameOption(it) }
        return MemberLoad(
            kind = kind,
            source = LoadSource.METHOD_CALL,
            alias = loadedName.substringAfterLast('.'),
            loadedName = loadedName,
            className = className,
            methodName = null,
            offset = literal.textOffset,
        )
    }

    override fun getActionText(dataContext: DataContext): String? {
        return null
    }
}
