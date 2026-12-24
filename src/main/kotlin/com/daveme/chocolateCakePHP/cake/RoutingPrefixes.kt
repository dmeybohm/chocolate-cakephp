package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.core.Settings
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.ArrayCreationExpression
import com.jetbrains.php.lang.psi.elements.ClassReference
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

/**
 * The CakePHP 2 routing prefixes found in the project's code: the literal `Routing.prefixes` the
 * app's `Config/core.php` and `Config/bootstrap.php` leave written, and the literal `prefix` keys
 * of the `Router::connect()` calls in each unit's `Config/routes.php`.
 */
fun detectedCakeTwoRoutingPrefixes(project: Project, settings: Settings): Set<String> {
    val psiManager = PsiManager.getInstance(project)
    val result = linkedSetOf<String>()
    val appDirectory = settings.configuredDirectory(settings.cakeTwoAppDirectory) ?: return result
    for (path in listOf("Config/core.php", "Config/bootstrap.php")) {
        val config = appDirectory.findFileByRelativePath(path)?.let { psiManager.findFile(it) } ?: continue
        for (call in PsiTreeUtil.findChildrenOfType(config, MethodReference::class.java)) {
            if (call.name != "write") {
                continue
            }
            val written = writtenPrefixes(call.parameterList?.parameters ?: continue) ?: continue
            // A write the file always runs replaces the list; one under a condition may not run:
            if (call.parent?.parent?.parent is PsiFile) {
                result.clear()
            }
            result.addAll(written)
        }
    }
    for (unit in cakeTwoUnits(settings)) {
        val routes = unit.directory.findFileByRelativePath("Config/routes.php")
            ?.let { psiManager.findFile(it) }
            ?: continue
        for (call in PsiTreeUtil.findChildrenOfType(routes, MethodReference::class.java)) {
            if (call.name != "connect" || (call.classReference as? ClassReference)?.name != "Router") {
                continue
            }
            val target = call.parameterList?.parameters?.getOrNull(1) as? ArrayCreationExpression ?: continue
            for (element in target.hashElements) {
                if ((element.key as? StringLiteralExpression)?.contents == "prefix") {
                    (element.value as? StringLiteralExpression)?.contents?.let { result.add(it) }
                }
            }
        }
    }
    return result.filter { it.isNotBlank() }.toSet()
}

/**
 * The routing prefixes a `Configure::write()` call with [arguments] writes, or null when it
 * does not write them: the value of `Routing.prefixes`, or of the `prefixes` key of `Routing`,
 * given as a key and a value or as an array of keys. A `Routing` without the key writes none.
 */
private fun writtenPrefixes(arguments: Array<PsiElement>): List<String>? =
    when (val first = arguments.getOrNull(0)) {
        is StringLiteralExpression -> prefixesWrittenTo(first.contents, arguments.getOrNull(1))
        is ArrayCreationExpression -> first.hashElements
            .mapNotNull { element ->
                (element.key as? StringLiteralExpression)?.let { prefixesWrittenTo(it.contents, element.value) }
            }
            .takeIf { it.isNotEmpty() }
            ?.flatten()
        else -> null
    }

private fun prefixesWrittenTo(key: String, value: PsiElement?): List<String>? = when (key) {
    "Routing.prefixes" -> prefixList(value)
    "Routing" -> (value as? ArrayCreationExpression)?.hashElements
        ?.filter { (it.key as? StringLiteralExpression)?.contents == "prefixes" }
        ?.flatMap { prefixList(it.value) }
        .orEmpty()
    else -> null
}

// array('admin', 'manager'), or 'admin' for a single prefix
private fun prefixList(value: PsiElement?): List<String> = when (value) {
    is StringLiteralExpression -> listOf(value.contents)
    is ArrayCreationExpression ->
        PsiTreeUtil.findChildrenOfType(value, StringLiteralExpression::class.java).map { it.contents }
    else -> emptyList()
}
