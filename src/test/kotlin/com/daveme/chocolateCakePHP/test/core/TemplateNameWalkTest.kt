package com.daveme.chocolateCakePHP.test.core

import com.daveme.chocolateCakePHP.view.template.templateNameLiterals
import com.daveme.chocolateCakePHP.view.template.templateNamesFromExpression
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.jetbrains.php.lang.PhpFileType
import com.jetbrains.php.lang.psi.elements.FunctionReference

class TemplateNameWalkTest : BasePlatformTestCase() {

    // The argument of the last probe() call in [code]:
    private fun argumentOf(code: String): PsiElement {
        val file = myFixture.configureByText(PhpFileType.INSTANCE, "<?php\n$code\n")
        return PsiTreeUtil.findChildrenOfType(file, FunctionReference::class.java)
            .last { it.name == "probe" }.parameters.first()
    }

    private class Case(val label: String, val code: String, vararg val names: String)

    private val cases = listOf(
        Case("single quoted", "probe('a');", "a"),
        Case("double quoted", "probe(\"a\");", "a"),
        Case("escaped quote", "probe('it\\'s');", "it\\'s"),
        Case("escape sequence", "probe(\"a\\tb\");", "a\\tb"),
        Case("ternary", "probe(\$c ? 'a' : 'b');", "a", "b"),
        Case("short ternary", "probe(\$c ?: 'b');", "b"),
        Case("short ternary of a literal", "probe('a' ?: 'b');", "a", "b"),
        Case("short ternary of a variable", "\$v = 'a'; probe(\$v ?: 'b');", "a", "b"),
        Case("null coalescing", "\$v = 'a'; probe(\$v ?? 'b');"),
        Case("match", "probe(match (\$x) { 1 => 'a', 2, 3 => 'b', default => 'c' });", "a", "b", "c"),
        Case("match without default", "probe(match (\$x) { 1 => 'a', 2 => 'b' });", "a", "b"),
        Case("parentheses", "probe(('a'));", "a"),
        Case("ternary in match", "probe(match (\$x) { 1 => \$c ? 'a' : 'b', default => ('c') });", "a", "b", "c"),
        Case("variable", "\$v = 'a'; probe(\$v);", "a"),
        Case("variable assigned in branches", "if (\$c) { \$v = 'a'; } else { \$v = 'b'; } probe(\$v);", "a", "b"),
        Case("variable assigned twice", "\$v = 'a'; \$v = 'b'; probe(\$v);", "a", "b"),
        Case("variable assigned after", "probe(\$v); \$v = 'a';"),
        Case("variable appended to", "\$v = 'a'; \$v .= 'b'; probe(\$v);", "a"),
        Case("variable of a variable", "\$a = 'x'; \$b = \$a; probe(\$b);", "x"),
        Case(
            "variable of a ternary of variables",
            "\$a = 'x'; \$b = 'y'; \$v = \$c ? \$a : \$b; probe(\$v);",
            "x", "y",
        ),
        Case("chained assignment", "\$a = \$b = 'x'; probe(\$a);"),
        Case("assignment cycle", "\$a = \$b; \$b = \$a; probe(\$a);"),
        Case("self reference", "\$a = 'y'; \$a = \$a ?: 'x'; probe(\$a);", "y", "x"),
        Case("unassigned variable", "probe(\$v);"),
        Case("this", "probe(\$this);"),
        Case("field", "probe(\$this->name);"),
        Case("call", "probe(strtolower('A'));"),
        Case("interpolated", "\$y = \$c ? 'a' : 'b'; probe(\"x_\$y\");", "x_a", "x_b"),
        Case("interpolated in braces", "\$y = \$c ? 'a' : 'b'; probe(\"x_{\$y}\");", "x_a", "x_b"),
        Case("interpolated dollar brace", "\$y = 'a'; probe(\"x_\${y}\");", "x_a"),
        Case("interpolated field", "probe(\"x_{\$this->name}\");"),
        Case("interpolated unassigned", "probe(\"x_\$y\");"),
        Case("interpolated twice", "\$y = 'a'; probe(\"\$y/\$y\");"),
        Case(
            "interpolated two variables",
            "\$y = \$c ? 'a' : 'b'; \$z = \$c ? 'c' : 'd'; probe(\"\$y/\$z\");",
            "a/c", "a/d", "b/c", "b/d",
        ),
        Case("concatenation", "\$y = \$c ? 'a' : 'b'; probe('x_' . \$y);", "x_a", "x_b"),
        Case("concatenation of literals", "probe('a' . 'b');", "ab"),
        Case("concatenation of three", "\$y = 'a'; probe('x/' . \$y . '/z');", "x/a/z"),
        Case("concatenation with a ternary", "probe('x_' . (\$c ? 'a' : 'b'));", "x_a", "x_b"),
        Case("concatenation with a comment", "probe('a' . /* c */ 'b');", "ab"),
        Case("concatenation with an interpolated string", "\$y = 'a'; \$z = 'b'; probe(\"x_\$y\" . \$z);", "x_ab"),
        Case("concatenation ending in a slash", "probe('a' . '/');"),
        Case(
            "more names than the limit",
            "\$y = match (\$x) { 1 => 'a', 2 => 'b', 3 => 'c', default => 'd' }; \$z = \$c ? 'e' : (\$d ? 'f' : 'g'); probe(\"\$y/\$z\");",
        ),
        Case("heredoc", "probe(<<<EOT\nabc\nEOT\n);", "abc"),
        Case("nowdoc", "probe(<<<'EOT'\nabc\nEOT\n);", "abc"),
        Case("interpolated heredoc", "\$y = 'a'; probe(<<<EOT\nx_\$y\nEOT\n);", "x_a"),
        Case("variable of a heredoc", "\$v = <<<EOT\nabc\nEOT;\nprobe(\$v);", "abc"),
        Case("in a method", "class C { function m() { \$v = 'a'; probe(\$v); } }", "a"),
        Case("parameter", "class C { function m(\$v) { probe(\$v); } }"),
        Case("assigned in another method", "class C { function a() { \$v = 'a'; } function m() { probe(\$v); } }"),
        Case("in a function", "function f() { \$v = 'a'; probe(\$v); }", "a"),
        Case("assigned outside a closure", "\$v = 'a'; \$f = function () use (\$v) { probe(\$v); };"),
        Case("assigned in a closure", "\$f = function () { \$v = 'a'; probe(\$v); };", "a"),
        Case("assigned in an earlier closure", "\$f = function () { \$v = 'a'; }; probe(\$v);"),
        Case("assigned outside an arrow function", "\$v = 'a'; \$f = fn () => probe(\$v);"),
        Case("assigned outside a static closure", "\$v = 'a'; \$f = static function () { probe(\$v); };"),
        Case(
            "in a closure in a method",
            "class C { function m() { \$v = 'a'; \$f = function () { \$v = 'b'; }; probe(\$v); } }",
            "a",
        ),
    )

    fun `test the names an expression can have`() {
        val differing = cases.map { it to templateNamesFromExpression(argumentOf(it.code)) }
            .filter { (case, names) -> names != case.names.toList() }
            .map { (case, names) -> "${case.label}: expected ${case.names.toList()}, read $names" }
        assertEquals("", differing.joinToString("\n"))
    }

    fun `test a literal in the expression is not reached through a variable`() {
        val literal = templateNameLiterals(argumentOf("probe(\$c ? 'a' : 'b');")).first()
        assertEquals("'a'", literal.literal.text)
        assertFalse(literal.throughVariable)
        assertEmpty(literal.holeLiterals)
    }

    fun `test a literal assigned to a variable is reached through it`() {
        val literal = templateNameLiterals(argumentOf("\$v = 'a'; probe(\$v);")).single()
        assertEquals("'a'", literal.literal.text)
        assertTrue(literal.throughVariable)
    }

    fun `test an expanded name has the string that builds it and the literals it is built from`() {
        val argument = argumentOf("\$y = \$c ? 'a' : 'b'; probe(\"x_\$y\");")
        val literals = templateNameLiterals(argument)
        assertEquals(listOf("x_a", "x_b"), literals.map { it.name })
        assertEquals(listOf(argument, argument), literals.map { it.literal })
        assertEquals(listOf(listOf("'a'"), listOf("'b'")), literals.map { literal -> literal.holeLiterals.map { it.text } })
        assertFalse(literals.any { it.throughVariable })
    }
}
