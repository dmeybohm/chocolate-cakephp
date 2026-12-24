package com.daveme.chocolateCakePHP.core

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
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

/**
 * The names of PHP's built-in types, in lower case.
 */
val PRIMITIVE_TYPES: Set<String> = setOf(
    "int", "float", "string", "bool", "array", "object",
    "callable", "iterable", "void", "mixed", "null",
    "integer", "boolean", "double"
)

/**
 * The classes that extend [fqn] at any depth.
 */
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

/**
 * The classes named in [classes], each with its parent class, its traits and the interfaces it
 * implements.
 */
fun PhpIndex.getAllAncestorTypesFromFQNs(classes: List<String>): List<PhpClass> {
    val result = ArrayList<PhpClass>()
    classes.forEach {
        val directClasses = getClassesByFQN(it)

        val superClasses = ArrayList<PhpClass>()
        directClasses.forEach directSubclasses@{
            val superClass = it.superClass ?: return@directSubclasses
            superClasses.add(superClass)
        }

        val interfaces = ArrayList<PhpClass>()
        directClasses.forEach {
            interfaces += it.implementedInterfaces
        }

        val traits = ArrayList<PhpClass>()
        directClasses.forEach {
            traits += it.traits
        }

        result += directClasses + superClasses + traits + interfaces
    }

    return result
}

/**
 * The nearest parent of [element] that is a [clazz], or null.
 */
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

/**
 * The class a string literal or a `::class` constant names, or null for any other element.
 */
fun PsiElement.getStringifiedClassOrNull(): String? = when (this) {
    is StringLiteralExpression -> this.contents.absoluteClassName()
    is ClassConstantReference -> this.getStaticClassRefOrNull()
    else -> null
}

/**
 * The class a `::class` constant names, or null for any other constant.
 */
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
