package com.daveme.chocolateCakePHP.entity

import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.UNRESOLVABLE_FIELD_SIGNATURE
import com.daveme.chocolateCakePHP.core.classOfReceiverSignature
import com.daveme.chocolateCakePHP.core.classesOfReceiverSignature
import com.daveme.chocolateCakePHP.core.fieldSignatureParts
import com.daveme.chocolateCakePHP.core.lookupCompleteType
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.resolve.types.PhpType

private val NON_ENTITY_SUFFIXES = listOf(
    "Controller", "Table", "Component", "Helper", "View", "Cell", "Behavior",
)

private val FIELD_NAME = Regex("[a-z_][A-Za-z0-9_]*")

/**
 * The type of an entity's field backed by an accessor or an association, from PhpStorm's own
 * field signature, or null to leave the field to native resolution.
 */
fun completeEntityField(expression: String, project: Project): PhpType? {
    val (receiver, fieldName) = fieldSignatureParts(expression)
        ?.takeIf { FIELD_NAME.matches(it.fieldName) }
        ?: return null
    val receiverClass = classOfReceiverSignature(receiver)
    if (receiverClass != null && receiverClass.isNeverAnEntity()) {
        return null
    }
    val settings = Settings.getInstance(project)
    if (!settings.enabled || !settings.cakeThreeOrLaterEnabled || DumbService.getInstance(project).isDumb) {
        return null
    }
    val phpIndex = PhpIndex.getInstance(project)
    val classNames = if (receiverClass != null) {
        listOf(receiverClass)
    } else {
        classesOfReceiverSignature(project, phpIndex, receiver)
    }
    if (classNames.isEmpty()) {
        return null
    }
    val entities = EntityAccessors.entityClasses(phpIndex, classNames) ?: return null
    if (entities.isEmpty()) {
        return frameworkReceiverType(phpIndex, receiverClass, classNames, fieldName)
    }
    // A non-null result here stops PhpStorm from resolving the field natively, for every
    // receiver class, so one class without an answer leaves them all to native resolution:
    val result = PhpType()
    for (entity in entities) {
        if (entity.findFieldByName(fieldName, false) != null) {
            return null
        }
        // An accessor named for an association receives the association's value:
        val getter = EntityAccessors.tableOf(project, entity).getter(entity, fieldName)
        val type = if (getter != null) {
            getterType(project, phpIndex, getter)
        } else {
            associationPropertiesOf(project, phpIndex, entity)[fieldName]?.type
        }
        result.add(type ?: return null)
    }
    return result.takeUnless { it.isEmpty }
}

// A table method declares a framework entity type, and the entity it really returns reaches
// the field through another signature, so its __get() should not add to that answer:
private fun frameworkReceiverType(
    phpIndex: PhpIndex,
    receiverClass: String?,
    classNames: List<String>,
    fieldName: String
): PhpType? {
    val declaresField = classNames.any { name ->
        phpIndex.getAnyByFQN(name).any { it.findFieldByName(fieldName, false) != null }
    }
    return if (receiverClass != null || declaresField) {
        null
    } else {
        PhpType().add(UNRESOLVABLE_FIELD_SIGNATURE)
    }
}

/**
 * The type of the field a getter backs: its stated return type, or else the inferred one.
 */
fun getterType(project: Project, phpIndex: PhpIndex, getter: Method): PhpType {
    val stated = PhpType()
    getter.typeDeclaration?.let { stated.add(it.type) }
    getter.docComment?.returnTag?.let { stated.add(it.type) }
    return (if (stated.isEmpty) getter.type else stated).lookupCompleteType(project, phpIndex, null)
}

private fun String.isNeverAnEntity(): Boolean =
    !contains("\\Entity\\", ignoreCase = true) && NON_ENTITY_SUFFIXES.any { endsWith(it, ignoreCase = true) }
