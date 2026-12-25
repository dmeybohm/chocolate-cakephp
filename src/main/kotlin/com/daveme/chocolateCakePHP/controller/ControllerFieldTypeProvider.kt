package com.daveme.chocolateCakePHP.controller

import com.daveme.chocolateCakePHP.cake.CONTROLLER_FIELD_SIGNATURE_KEY
import com.daveme.chocolateCakePHP.cake.componentOrModelTypeFromFieldName
import com.daveme.chocolateCakePHP.cake.configuredFieldSignature
import com.daveme.chocolateCakePHP.cake.configuredFieldSignatureParts
import com.daveme.chocolateCakePHP.cake.isAnyControllerClass
import com.daveme.chocolateCakePHP.cake.isCakeTwoModel
import com.daveme.chocolateCakePHP.cake.isConfiguredFieldSignature
import com.daveme.chocolateCakePHP.cake.nestedTableSignature
import com.daveme.chocolateCakePHP.cake.nestedTableSignatureParts
import com.daveme.chocolateCakePHP.cake.possibleTableClasses
import com.daveme.chocolateCakePHP.configuredmember.ConfiguredMemberService
import com.daveme.chocolateCakePHP.configuredmember.MemberKind
import com.daveme.chocolateCakePHP.configuredmember.controllerConventionType
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.lookupCompleteType
import com.daveme.chocolateCakePHP.core.startsWithUppercaseCharacter
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.FieldReference
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.jetbrains.php.lang.psi.elements.PhpNamedElement
import com.jetbrains.php.lang.psi.elements.PhpTypedElement
import com.jetbrains.php.lang.psi.elements.Variable
import com.jetbrains.php.lang.psi.resolve.types.PhpType
import com.jetbrains.php.lang.psi.resolve.types.PhpTypeProvider4

private val nonModelClassSuffixes = listOf("Controller", "Component", "Helper", "View")

/**
 * What a model chain signature says: the names of the fields, and the types of the receiver they
 * start from.
 */
private data class ModelChainSignatureParts(val fieldNames: List<String>, val receiverTypes: List<String>)

/**
 * Types the components, tables and models read from a controller, such as `$this->Flash` and
 * `$this->Movies->Articles`, and the associations read from a CakePHP 2 model.
 */
class ControllerFieldTypeProvider : PhpTypeProvider4 {

    companion object {
        private const val MODEL_CHAIN_PREFIX = "#${CONTROLLER_FIELD_SIGNATURE_KEY}m"
        private const val MAX_MODEL_CHAIN_LENGTH = 10

        // The fields of a chain such as $this->Movie->Director, and the types of the receiver it
        // starts from, so complete() can resolve each link against the class the previous one gave:
        private fun modelChainSignature(fieldNames: List<String>, receiver: PhpTypedElement): String {
            val receiverTypes = receiver.type.types
                .filter { !it.contains(CONTROLLER_FIELD_SIGNATURE_KEY) && !it.contains('|') }
            return MODEL_CHAIN_PREFIX + fieldNames.joinToString(".") +
                CONTROLLER_FIELD_SIGNATURE_KEY + receiverTypes.joinToString("|")
        }

        /**
         * The field names and the receiver types of a signature [modelChainSignature] gave.
         */
        private fun modelChainSignatureParts(signature: String): ModelChainSignatureParts? {
            val chain = signature.removePrefix(MODEL_CHAIN_PREFIX)
            val fieldNames = chain.substringBefore(CONTROLLER_FIELD_SIGNATURE_KEY).split('.')
            val receiverTypes = chain.substringAfter(CONTROLLER_FIELD_SIGNATURE_KEY, "")
            if (fieldNames.any { it.isEmpty() } || receiverTypes.isEmpty()) {
                return null
            }
            return ModelChainSignatureParts(fieldNames, receiverTypes.split('|').filter { it.isNotEmpty() })
        }
    }

    override fun getKey(): Char = CONTROLLER_FIELD_SIGNATURE_KEY

    override fun getType(psiElement: PsiElement): PhpType? {
        if (psiElement !is FieldReference) {
            return null
        }
        val settings = Settings.getInstance(psiElement.project)
        if (!settings.enabled) {
            return null
        }
        val classReference = psiElement.classReference ?: return null
        val fieldReferenceName = psiElement.name ?: return null

        if (!fieldReferenceName.startsWithUppercaseCharacter()) {
            return null
        }

        val childReference = psiElement.firstChild as? FieldReference
        if (childReference != null) {
            return nestedPropertyType(psiElement, settings)
        }

        // Each controller the receiver may be is resolved against its own configured members:
        val result = PhpType()
        val referenceType = classReference.type.filterUnknown()
        for (type in referenceType.types) {
            if (!type.isAnyControllerClass()) {
                continue
            }
            if (type.startsWith("\\")) {
                // Defer lookup to complete() to consult the configured members of the controller.
                result.add(configuredFieldSignature(type, fieldReferenceName))
            } else {
                result.add(componentOrModelTypeFromFieldName(settings, fieldReferenceName))
            }
        }
        if (result.isEmpty && settings.cakeTwoEnabled && isThisInPossibleModel(psiElement)) {
            // $this->Author inside a CakePHP 2 model:
            return PhpType().add(modelChainSignature(listOf(fieldReferenceName), classReference))
        }
        return if (result.isEmpty) null else result
    }

    /**
     * The type of a chain of model references, such as `$this->Movie->Writer->Script`.
     */
    private fun nestedPropertyType(
        psiElement: FieldReference,
        settings: Settings
    ): PhpType? {
        var element = psiElement
        val fieldNames = mutableListOf<String>()
        while (element.firstChild != null) {
            val name = element.name
            if (name == null || !name.startsWithUppercaseCharacter()) {
                return null
            }
            fieldNames.add(0, name)
            val child = element.firstChild
            if (child is FieldReference) {
                element = child
            } else {
                break
            }
        }
        val result = PhpType()
        if (settings.cakeThreeOrLaterEnabled) {
            // Defer lookup to complete.
            result.add(nestedTableSignature(fieldNames.first(), fieldNames.last()))
        }
        if (settings.cakeTwoEnabled) {
            val receiver = element.classReference ?: return result.takeUnless { it.isEmpty }
            result.add(modelChainSignature(fieldNames, receiver))
        }
        return result.takeUnless { it.isEmpty }
    }

    private fun isThisInPossibleModel(fieldReference: FieldReference): Boolean {
        val variable = fieldReference.classReference as? Variable ?: return false
        if (variable.name != "this") {
            return false
        }
        val className = PsiTreeUtil.getParentOfType(fieldReference, PhpClass::class.java)?.name
            ?: return false
        return nonModelClassSuffixes.none { className.endsWith(it, ignoreCase = true) }
    }

    override fun complete(expression: String, project: Project): PhpType? {
        if (DumbService.getInstance(project).isDumb) {
            return null
        }

        if (isConfiguredFieldSignature(expression)) {
            val (receiverClass, fieldName) = configuredFieldSignatureParts(expression) ?: return null
            return configuredFieldType(receiverClass, fieldName, project)
        }
        if (expression.startsWith(MODEL_CHAIN_PREFIX)) {
            val (fieldNames, receiverTypes) = modelChainSignatureParts(expression) ?: return null
            return modelChainType(fieldNames, receiverTypes, project)
        }
        val (firstFieldName, targetFieldName) = nestedTableSignatureParts(expression) ?: return null
        val settings = Settings.getInstance(project)
        if (!settings.cakeThreeOrLaterEnabled) {
            return null
        }
        val result = PhpType()
        cakeThreeAndLaterClasses(PhpIndex.getInstance(project), settings, firstFieldName, targetFieldName)
            .forEach { result.add(it.fqn) }
        return result.takeUnless { it.isEmpty }
    }

    private fun configuredFieldType(receiverClass: String, fieldName: String, project: Project): PhpType {
        val settings = Settings.getInstance(project)
        val result = PhpType()
        val configured = ConfiguredMemberService.memberType(
            project,
            listOf(receiverClass),
            setOf(MemberKind.COMPONENT, MemberKind.TABLE),
            fieldName
        )
        if (configured != null) {
            result.add(configured.type)
        }
        if (configured == null || !configured.hasInitializeLoad) {
            result.add(controllerConventionType(settings, fieldName, configured?.excludedKinds.orEmpty()))
        }
        return result
    }

    private fun modelChainType(fieldNames: List<String>, receiverTypes: List<String>, project: Project): PhpType? {
        if (fieldNames.size > MAX_MODEL_CHAIN_LENGTH) {
            return null
        }
        val phpIndex = PhpIndex.getInstance(project)
        val receiverType = PhpType()
        receiverTypes.forEach { receiverType.add(it) }
        var receivers = receiverType.lookupCompleteType(project, phpIndex, null).types
            .filter { it.startsWith("\\") }
        var result: PhpType? = null
        for (fieldName in fieldNames) {
            val linkType = chainLinkType(project, phpIndex, receivers, fieldName) ?: return null
            receivers = linkType.types.toList()
            result = linkType
        }
        return result
    }

    // A controller resolves the link through its configured members, and a CakePHP 2 model
    // through its associations:
    private fun chainLinkType(
        project: Project,
        phpIndex: PhpIndex,
        receivers: List<String>,
        fieldName: String,
    ): PhpType? {
        val result = PhpType()
        receivers.filter { it.isAnyControllerClass() }
            .forEach { result.add(configuredFieldType(it, fieldName, project)) }
        val models = receivers.filter { phpIndex.isCakeTwoModel(it) }
        if (models.isNotEmpty()) {
            val configured = ConfiguredMemberService.memberType(
                project,
                models,
                setOf(MemberKind.ASSOCIATION),
                fieldName,
            )
            configured?.let { result.add(it.type) }
            // An association bound from another receiver with bindModel() still resolves by name:
            if ((configured == null || !configured.hasInitializeLoad) && phpIndex.isCakeTwoModel("\\$fieldName")) {
                result.add("\\$fieldName")
            }
        }
        return result.takeUnless { it.isEmpty }
    }

    private fun cakeThreeAndLaterClasses(
        phpIndex: PhpIndex,
        settings: Settings,
        firstFieldName: String,
        targetFieldName: String
    ): Collection<PhpClass> {
        val firstClasses = phpIndex.possibleTableClasses(settings, firstFieldName)
        if (firstClasses.isEmpty()) {
            return emptyList()
        }
        return phpIndex.possibleTableClasses(settings, targetFieldName)
    }

    // We use the default signature processor exclusively:
    override fun getBySignature(
        expression: String,
        visited: Set<String>,
        depth: Int,
        project: Project
    ): Collection<PhpNamedElement> = emptyList()
}
