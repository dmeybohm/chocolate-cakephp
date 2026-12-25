package com.daveme.chocolateCakePHP.model

import com.daveme.chocolateCakePHP.cake.configuredFieldSignatures
import com.daveme.chocolateCakePHP.cake.hasFetchTableMethodCall
import com.daveme.chocolateCakePHP.cake.hasGetTableLocatorMethodCall
import com.daveme.chocolateCakePHP.cake.hasTableRegistryGetCall
import com.daveme.chocolateCakePHP.cake.isAnyTableClass
import com.daveme.chocolateCakePHP.cake.isDefinitelyTableClass
import com.daveme.chocolateCakePHP.cake.isProbablyTableRegistryClass
import com.daveme.chocolateCakePHP.cake.possibleTableClasses
import com.daveme.chocolateCakePHP.configuredmember.ConfiguredMemberService
import com.daveme.chocolateCakePHP.configuredmember.MemberKind
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.lookupCompleteType
import com.daveme.chocolateCakePHP.core.startsWithUppercaseCharacter
import com.daveme.chocolateCakePHP.core.substringOrNull
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.FieldReference
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.PhpNamedElement
import com.jetbrains.php.lang.psi.elements.PhpTypedElement
import com.jetbrains.php.lang.psi.elements.Variable
import com.jetbrains.php.lang.psi.resolve.types.PhpType
import com.jetbrains.php.lang.psi.resolve.types.PhpTypeProvider4
import org.jetbrains.annotations.VisibleForTesting

/**
 * Types an association of a table, such as `$this->Movies->Articles`, as the association and the
 * table class it leads to.
 */
class AssociatedTableTypeProvider : PhpTypeProvider4 {

    companion object {
        private const val TYPE_PROVIDER_CHAR = '\u8317'
        private const val END_CHAR = '\u8301'

        fun isAssociationSignature(type: String): Boolean = type.startsWith("#$TYPE_PROVIDER_CHAR")

        @VisibleForTesting
        internal fun signatureOf(association: DeferredAssociation): String =
            when (association) {
                is DeferredAssociation.InChain ->
                    "#$TYPE_PROVIDER_CHAR.v1.${association.name}.${association.receiverSignature}$END_CHAR"
                is DeferredAssociation.OfTable ->
                    "#$TYPE_PROVIDER_CHAR.v2.${association.name}.${association.tableSignature}$END_CHAR"
                is DeferredAssociation.OfThis ->
                    "#$TYPE_PROVIDER_CHAR.v3.${association.name}.${association.tableClass}"
            }

        /**
         * Reads a signature as [complete] is given it, whole.
         */
        @VisibleForTesting
        internal fun associationToComplete(expression: String): DeferredAssociation? =
            expression.substringOrNull(2)?.let { associationBySignature(it) }

        /**
         * Reads a signature as [getBySignature] is given it, without the `#` and the key.
         */
        @VisibleForTesting
        internal fun associationBySignature(expression: String): DeferredAssociation? {
            val version = expression.substringOrNull(1, 3) ?: return null
            val fields = expression.substringOrNull(4) ?: return null
            val name = fields.substringBefore('.')
            return when (version) {
                // The platform also asks for this one cut off after the name, with no receiver:
                "v1" -> DeferredAssociation.InChain(name, fields.substringAfter('.', "").substringBefore(END_CHAR))
                "v2" -> {
                    val tableSignature = fields.substringAfter('.', "").substringBefore(END_CHAR, "")
                    if (name.isEmpty() || tableSignature.isEmpty()) {
                        null
                    } else {
                        DeferredAssociation.OfTable(name, tableSignature)
                    }
                }
                "v3" -> DeferredAssociation.OfThis(name, fields.substringAfter('.'))
                else -> null
            }
        }
    }

    /**
     * An association whose type is worked out once the indexes can be read.
     */
    @VisibleForTesting
    internal sealed interface DeferredAssociation {
        val name: String

        /**
         * `$this->Articles` where another field is read from it, as in `$this->Articles->Movies`.
         */
        data class InChain(override val name: String, val receiverSignature: String) : DeferredAssociation

        /**
         * `$movies->Articles`, on a variable, a field or a call that gives a table.
         */
        data class OfTable(override val name: String, val tableSignature: String) : DeferredAssociation

        /**
         * `$this->Authors` inside a table class.
         */
        data class OfThis(override val name: String, val tableClass: String) : DeferredAssociation
    }

    override fun getKey(): Char = TYPE_PROVIDER_CHAR

    override fun getType(psiElement: PsiElement): PhpType? {
        val fieldReference = psiElement as? FieldReference ?: return null
        val fieldName = fieldReference.name ?: return null
        val settings = Settings.getInstance(fieldReference.project)
        if (!settings.cakeThreeOrLaterEnabled || !fieldName.startsWithUppercaseCharacter()) {
            return null
        }
        val association = deferredAssociation(fieldReference, fieldName) ?: return null
        return PhpType().add(signatureOf(association))
    }

    private fun deferredAssociation(fieldReference: FieldReference, fieldName: String): DeferredAssociation? {
        val ownTable = thisTableClass(fieldReference)
        if (ownTable != null) {
            return DeferredAssociation.OfThis(fieldName, ownTable)
        }
        val parent = fieldReference.parent
        if (parent is FieldReference) {
            return associationInChain(fieldReference, fieldName, parent)
        }
        val tableSignature = when (val receiver = fieldReference.firstChild) {
            is Variable -> tableSignatureOfVariable(receiver)
            is FieldReference -> receiverSignature(receiver) // $this->Movies->Articles
            is MethodReference -> tableSignatureOfCall(receiver)
            else -> null
        }
        return tableSignature?.let { DeferredAssociation.OfTable(fieldName, it) }
    }

    // $this->Articles->Movies:
    private fun associationInChain(
        fieldReference: FieldReference,
        fieldName: String,
        parent: FieldReference
    ): DeferredAssociation? {
        val parentFieldName = parent.name ?: return null
        if (!parentFieldName.startsWithUppercaseCharacter()) {
            return null
        }
        return DeferredAssociation.InChain(fieldName, receiverSignature(fieldReference.firstChild))
    }

    // $movies = $this->fetchTable("Movies");
    // $movies->Articles
    //
    // $movies = TableRegistry::get("Movies");
    // $movies->Articles
    //
    // $movies = $this->getTableLocator()->get("Movies");
    // $movies->Articles
    private fun tableSignatureOfVariable(variable: Variable): String? =
        variable.signature.takeIf {
            it.hasFetchTableMethodCall() || it.hasGetTableLocatorMethodCall() || it.hasTableRegistryGetCall()
        }

    // $this->fetchTable("Movies")->Articles
    // $this->getTableLocator()->get("Movies")->Articles
    // TableRegistry::get("Movies")->Articles
    private fun tableSignatureOfCall(call: MethodReference): String? {
        val givesTable = call.name.equals("fetchTable", ignoreCase = true) ||
            isTableLocatorCall(call) ||
            isTableRegistryGetCall(call)
        return if (givesTable) call.signature else null
    }

    override fun complete(expression: String, project: Project): PhpType? {
        if (DumbService.getInstance(project).isDumb) {
            return null
        }

        val association = associationToComplete(expression) ?: return null
        val settings = Settings.getInstance(project)
        if (!settings.cakeThreeOrLaterEnabled) {
            return null
        }
        val phpIndex = PhpIndex.getInstance(project)
        val receiverTables = when (association) {
            is DeferredAssociation.InChain ->
                receiverTableClasses(project, phpIndex, association.receiverSignature)
            is DeferredAssociation.OfThis -> listOf(association.tableClass)
            is DeferredAssociation.OfTable -> return null
        }
        return configuredAssociationType(phpIndex, settings, association.name, receiverTables)
    }

    override fun getBySignature(
        expression: String,
        visited: Set<String>,
        depth: Int,
        project: Project
    ): Collection<PhpNamedElement?> {
        if (DumbService.getInstance(project).isDumb) {
            return emptyList()
        }

        val settings = Settings.getInstance(project)
        if (!settings.cakeThreeOrLaterEnabled) {
            return emptyList()
        }
        val association = associationBySignature(expression) as? DeferredAssociation.OfTable
            ?: return emptyList()
        return associationTableClasses(settings, association, visited)
    }

    private fun associationTableClasses(
        settings: Settings,
        association: DeferredAssociation.OfTable,
        visited: Set<String>
    ): Collection<PhpNamedElement> {
        val project = settings.project
        val phpIndex = PhpIndex.getInstance(project)

        // TODO I think we can't use getBySignature here because getBySignature() isn't
        //      implemented on the TableLocatorTypeProvider, but that may work better
        val varType = PhpType()
        association.tableSignature.split("|")
            .filter { !it.contains(TYPE_PROVIDER_CHAR) } // avoid recursion
            .forEach { varType.add(it) }

        val completeType = varType.lookupCompleteType(project, phpIndex, visited)
        if (completeType.types.isEmpty()) {
            return emptyList()
        }

        if (completeType.isDefinitelyTableClass()) {
            val tableTypes = completeType.types.filter { it.startsWith("\\") && it.isAnyTableClass() }
            val configured = ConfiguredMemberService.memberType(
                project,
                tableTypes,
                setOf(MemberKind.ASSOCIATION),
                association.name
            )
            val resultClasses = configured?.classes.orEmpty().toMutableList()
            if (configured == null || !configured.hasInitializeLoad) {
                resultClasses += phpIndex.possibleTableClasses(settings, association.name)
            }
            if (resultClasses.isNotEmpty()) {
                // todo add association classes?
                return resultClasses.distinct()
            }
        }
        return emptyList()
    }

    private fun configuredAssociationType(
        phpIndex: PhpIndex,
        settings: Settings,
        associationName: String,
        receiverTables: List<String>
    ): PhpType? {
        val configured = ConfiguredMemberService.memberType(
            settings.project,
            receiverTables,
            setOf(MemberKind.ASSOCIATION),
            associationName
        )
        val result = PhpType()
        if (configured != null && configured.classFqns.isNotEmpty()) {
            result.add(associationClassesType())
            result.add(configured.type)
        }
        if (configured == null || !configured.hasInitializeLoad) {
            possibleAssociationTableClasses(phpIndex, settings, associationName)
                ?.let { result.add(it) }
        }
        return if (result.isEmpty) null else result
    }

    private fun receiverSignature(receiver: PsiElement): String {
        val types = (receiver as? PhpTypedElement)?.type?.types.orEmpty()
            .filter { !it.contains(TYPE_PROVIDER_CHAR) } // avoid recursion
            .toMutableList()
        // The receiver's own type does not include the deferred controller field signature here:
        (receiver as? FieldReference)
            ?.let { types += configuredFieldSignatures(it) }
        return types.distinct().joinToString("|")
    }

    private fun receiverTableClasses(project: Project, phpIndex: PhpIndex, signature: String): List<String> {
        val receiverType = PhpType()
        signature.split("|")
            .filter { it.isNotEmpty() && !it.contains(TYPE_PROVIDER_CHAR) } // avoid recursion
            .forEach { receiverType.add(it) }
        if (receiverType.isEmpty) {
            return emptyList()
        }
        return receiverType.lookupCompleteType(project, phpIndex, null).types
            .filter { it.startsWith("\\") && it.isAnyTableClass() }
    }

    private fun possibleAssociationTableClasses(
        phpIndex: PhpIndex,
        settings: Settings,
        possibleTableName: String
    ): PhpType? {
        val resultClasses = phpIndex.possibleTableClasses(settings, possibleTableName)
        if (resultClasses.isNotEmpty()) {
            val result = associationClassesType()
            resultClasses.forEach { result.add(it.fqn) }
            return result
        }

        return null
    }

    private fun associationClassesType(): PhpType =
        PhpType()
            .add("\\Cake\\ORM\\Association\\BelongsTo")
            .add("\\Cake\\ORM\\Association\\BelongsToMany")
            .add("\\Cake\\ORM\\Association\\HasOne")
            .add("\\Cake\\ORM\\Association\\HasMany")

    // The table class of `$this` when the field is accessed directly on `$this` in a table.
    private fun thisTableClass(fieldReference: FieldReference): String? {
        val variable = fieldReference.firstChild as? Variable ?: return null
        if (variable.name != "this") {
            return null
        }
        return variable.type.types.firstOrNull {
            it.startsWith("\\") && it.isAnyTableClass() && !it.contains('.')
        }
    }

    private fun isTableLocatorCall(methodReference: MethodReference): Boolean {
        val child = methodReference.firstChild as? MethodReference ?: return false
        return child.name.equals("getTableLocator", ignoreCase = true)
    }

    private fun isTableRegistryGetCall(methodReference: MethodReference): Boolean {
        val classReference = methodReference.classReference ?: return false
        return methodReference.name.equals("get", ignoreCase = true) &&
            classReference.type.isProbablyTableRegistryClass()
    }
}
