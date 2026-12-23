package com.daveme.chocolateCakePHP.php

import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.patterns.PlatformPatterns
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiManager
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.PhpLangUtil
import com.jetbrains.php.lang.psi.elements.ClassConstantReference
import com.jetbrains.php.lang.psi.elements.ClassReference
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression
import com.jetbrains.php.lang.psi.resolve.types.PhpType

val PRIMITIVE_TYPES: Set<String> = setOf(
    "int", "float", "string", "bool", "array", "object",
    "callable", "iterable", "void", "mixed", "null",
    "integer", "boolean", "double"
)

fun PhpIndex.getAllSubclassesRecursively(
    fqn: String
): Collection<PhpClass> {
    val result = mutableSetOf<PhpClass>()
    val queue = ArrayDeque<String>()
    queue.add(fqn)
    val visited = mutableSetOf<String>()

    while (queue.isNotEmpty()) {
        ProgressManager.checkCanceled()

        val currentFqn = queue.removeFirst()
        if (!visited.add(currentFqn)) continue

        val directSubclasses = getDirectSubclasses(currentFqn)
        for (subclass in directSubclasses) {
            ProgressManager.checkCanceled()

            if (result.add(subclass)) {
                queue.add(subclass.fqn)
            }
        }
    }

    return result
}

fun PhpIndex.getAllAncestorTypesFromFQNs(classes: List<String>): List<PhpClass> {
    val result = ArrayList<PhpClass>()
    classes.map {
        val directClasses = getClassesByFQN(it)

        //
        // Add parent classes, traits, and interfaces:
        //
        val superClasses = ArrayList<PhpClass>()
        directClasses.map directSubclasses@  {
            val superClass = it.superClass ?: return@directSubclasses
            superClasses.add(superClass)
        }

        val interfaces = ArrayList<PhpClass>()
        directClasses.map {
            interfaces += it.implementedInterfaces
        }

        val traits = ArrayList<PhpClass>()
        directClasses.map {
            traits += it.traits
        }

        result += directClasses + superClasses + traits
    }

    return result
}

fun PhpIndex.phpClassesFromType(type: PhpType): Collection<PhpClass> {
    return type.types.asSequence()
        .map { klass ->
            this.getClassesByFQN(klass).asSequence()
        }
        .flatMap { it -> it }
        .toList()
}

fun Collection<PhpClass>.findFirstMethodWithName(methodName: String): Method? {
    return this.asSequence()
        .mapNotNull { it.findMethodByName(methodName) }
        .firstOrNull()
}

fun findParentWithClass(element: PsiElement, clazz: Class<out PsiElement>): PsiElement? {
    var iterationElement = element
    while (true) {
        val parent = iterationElement.parent ?: break
        if (PlatformPatterns.psiElement(clazz).accepts(parent)) {
            return parent
        }
        iterationElement = parent
    }
    return null
}

// Get the literal string contents, or ::class reference.
fun PsiElement.getStringifiedClassOrNull(): String? = when (this) {
    is StringLiteralExpression -> this.contents.absoluteClassName()
    is ClassConstantReference -> this.getStaticClassRefOrNull()
    else -> null
}

// If the constant is ::class, resolve it, and otherwise null.
fun ClassConstantReference.getStaticClassRefOrNull(): String? {
    if (!PhpLangUtil.equalsClassConstantNames(this.name, "class")) {
        return null
    }
    val reference = this.classReference as? ClassReference ?: return null
    return reference.fqn
}

fun VirtualFile.findElementAt(project: Project, offset: Int): PsiElement? {
    val psiFile = PsiManager.getInstance(project).findFile(this) ?: return null
    return psiFile.findElementAt(offset)
}
