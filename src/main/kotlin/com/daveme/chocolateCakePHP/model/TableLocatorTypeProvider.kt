package com.daveme.chocolateCakePHP.model

import com.daveme.chocolateCakePHP.cake.hasGetTableLocatorMethodCall
import com.daveme.chocolateCakePHP.cake.isAnyCellClass
import com.daveme.chocolateCakePHP.cake.isAnyControllerClass
import com.daveme.chocolateCakePHP.cake.isAnyTableClass
import com.daveme.chocolateCakePHP.cake.isConfiguredFieldSignature
import com.daveme.chocolateCakePHP.cake.isTableRegistryClass
import com.daveme.chocolateCakePHP.cake.nestedTableSignatureParts
import com.daveme.chocolateCakePHP.cake.possibleTableClasses
import com.daveme.chocolateCakePHP.cake.tableClassFqnFromLocatorCall
import com.daveme.chocolateCakePHP.cake.tableToEntityClass
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.lookupCompleteType
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.PhpExpression
import com.jetbrains.php.lang.psi.elements.PhpNamedElement
import com.jetbrains.php.lang.psi.resolve.types.PhpType
import com.jetbrains.php.lang.psi.resolve.types.PhpTypeProvider4

/**
 * What a call signature says: the name of the method, and the type it is called on.
 */
private data class CallSignatureParts(val methodName: String, val wrappedType: String)

/**
 * Types the calls that lead from a table to its entities: `$this->fetchTable('Movies')` as the table
 * class, `$this->Movies->find()` as a query that knows its table, and `$this->Movies->get($id)` as
 * the entity.
 */
class TableLocatorTypeProvider : PhpTypeProvider4 {

    companion object {
        private const val TYPE_PROVIDER_CHAR = '\u8316'

        // A method called on a table or a query, and the type that says which table it is for:
        private fun callSignature(methodName: String?, wrappedType: String): String =
            "#$TYPE_PROVIDER_CHAR.$methodName.$wrappedType"

        private fun isCallSignature(type: String): Boolean = type.startsWith("#$TYPE_PROVIDER_CHAR")

        /**
         * The method name and the wrapped type of a signature [callSignature] gave.
         */
        private fun callSignatureParts(signature: String): CallSignatureParts {
            // The wrapped type of an association signature has dots of its own:
            val (_, methodName, wrappedType) = signature.split('.', limit = 3)
            return CallSignatureParts(methodName, wrappedType)
        }
    }

    override fun getKey(): Char = TYPE_PROVIDER_CHAR

    override fun getType(psiElement: PsiElement): PhpType? {
        if (psiElement !is MethodReference) {
            return null
        }
        val settings = Settings.getInstance(psiElement.project)
        if (!settings.cakeThreeOrLaterEnabled) {
            return null
        }

        val receiver = psiElement.classReference ?: return null
        val name = psiElement.name
        return when {
            name.equals("fetchTable", ignoreCase = true) -> typeOfFetchTable(psiElement, receiver, settings)
            name.equals("get", ignoreCase = true) -> typeOfGet(psiElement, receiver, settings)
            else -> typeOfQueryOrTableCall(psiElement, receiver)
        }
    }

    private fun typeOfFetchTable(call: MethodReference, receiver: PhpExpression, settings: Settings): PhpType? {
        val isOnControllerOrCell = receiver.type.filterUnknown().types
            .any { it.isAnyControllerClass() || it.isAnyCellClass() }
        return if (isOnControllerOrCell) tableClassOf(call, settings) else null
    }

    // get() on a table locator gives a table, and on a table an entity:
    private fun typeOfGet(call: MethodReference, receiver: PhpExpression, settings: Settings): PhpType {
        for (type in receiver.type.types) {
            val nestedTable = nestedTableSignatureParts(type)?.fieldName
            if (
                type.hasGetTableLocatorMethodCall() ||
                (call.isStatic && type.isTableRegistryClass())
            ) {
                // $this->getTableLocator()->get("Movies")
                // TableRegistry::get("Movies")
                val tableClass = tableClassOf(call, settings)
                if (tableClass != null) {
                    return tableClass
                }
            } else if (type.startsWith("\\") && type.isAnyTableClass()) {
                // $this->Movies->get():
                return PhpType().add(type.tableToEntityClass())
            } else if (isConfiguredFieldSignature(type)) {
                // $this->Movies->get():
                return PhpType().add(callSignature(call.name, type))
            } else if (nestedTable != null) {
                // $this->Movies->Articles->get():
                return PhpType().add(callSignature(call.name, nestedTable))
            }
        }
        return PhpType()
    }

    private fun typeOfQueryOrTableCall(call: MethodReference, receiver: PhpExpression): PhpType? {
        val name = call.name

        // A query already has a type of this provider, which carries its table through the chain:
        for (type in receiver.type.types) {
            if (type.isPluginSpecificTypeForQueryBuilder()) {
                val unwrappedType = type.unwrapFromPluginSpecificTypeForQueryBuilder()
                return PhpType().add(callSignature(name, unwrappedType))
            } else if (isCallSignature(type)) {
                val (_, wrappedType) = callSignatureParts(type)
                return PhpType().add(callSignature(name, wrappedType))
            }
        }
        if (!name.equals("find", ignoreCase = true)) {
            return null
        }

        // $this->Movies->find():
        val configuredField = receiver.type.types.firstOrNull { isConfiguredFieldSignature(it) }
        if (configuredField != null) {
            return PhpType().add(callSignature(name, configuredField))
        }

        // $this->Movies->Reviews->find():
        val associationField = receiver.type.types
            .firstOrNull { AssociatedTableTypeProvider.isAssociationSignature(it) }
        if (associationField != null) {
            return PhpType().add(callSignature(name, associationField))
        }

        // TODO: handle incomplete types here by deferring lookup to
        //       complete method
        val receiverType = receiver.type.filterUnknown()
        if (!receiverType.isComplete) {
            return null
        }

        val result = PhpType()
        receiverType.types
            .filter { it.startsWith("\\") && it.isAnyTableClass() }
            .forEach { result.add(it.wrapInPluginSpecificTypeForQueryBuilder()) }
        return result
    }

    private fun tableClassOf(methodRef: MethodReference, settings: Settings): PhpType? {
        val tableClass = tableClassFqnFromLocatorCall(settings, methodRef) ?: return null
        return PhpType().add(tableClass)
    }

    override fun complete(expression: String, project: Project): PhpType {
        if (DumbService.getInstance(project).isDumb) {
            return PhpType()
        }

        val (invokingMethodName, wrappedType) = callSignatureParts(expression)

        if (isConfiguredFieldSignature(wrappedType) ||
            AssociatedTableTypeProvider.isAssociationSignature(wrappedType)
        ) {
            // Resolve the field to its table classes first:
            val result = PhpType()
            PhpIndex.getInstance(project).completeType(project, PhpType().add(wrappedType), null).types
                .filter { it.startsWith("\\") && it.isAnyTableClass() }
                .forEach { tableClass ->
                    if (invokingMethodName.equals("get", ignoreCase = true)) {
                        result.add(tableClass.tableToEntityClass())
                    } else {
                        result.add(complete(callSignature(invokingMethodName, tableClass), project))
                    }
                }
            return result
        }

        // $this->fetchTable('Movies')->find('xxx'): the SelectQuery type carries which table it is for.

        val result = PhpType()
        val settings = Settings.getInstance(project)

        // For non-find methods, check the return type is "SelectQuery".
        val phpIndex = PhpIndex.getInstance(project)
        if (
            invokingMethodName.equals("all", ignoreCase = true) &&
            wrappedType.isAnyTableClass()
        ) {
            val entityClass = wrappedType.tableToEntityClass()
            return PhpType().add("$entityClass[]")
        } else if (
            invokingMethodName.equals("get", ignoreCase = true)
        ) {
            val classes = phpIndex.possibleTableClasses(settings, wrappedType)
            classes.forEach { klass -> result.add(klass.fqn.tableToEntityClass()) }
            return result
        }

        // todo: cache method lists
        val cakeFiveClasses = phpIndex.getClassesByFQN("\\Cake\\ORM\\Query\\SelectQuery")
        val cakeFourClasses = phpIndex.getClassesByFQN("\\Cake\\ORM\\Query")

        (cakeFourClasses + cakeFiveClasses).forEach { klass ->
            val method = klass.findMethodByName(invokingMethodName) ?: return@forEach
            val returnType = method.type.lookupCompleteType(project, phpIndex, null)
            if (returnType.types.any { it.contains("Query", ignoreCase = true) }) {
                result.add(wrappedType.wrapInPluginSpecificTypeForQueryBuilder())
            }
        }

        return result
    }

    // We use the default signature processor exclusively:
    override fun getBySignature(
        expression: String,
        visited: Set<String>,
        depth: Int,
        project: Project
    ): Collection<PhpNamedElement> = emptyList()
}
