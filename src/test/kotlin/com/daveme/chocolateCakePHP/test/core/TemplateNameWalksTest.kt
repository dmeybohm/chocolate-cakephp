package com.daveme.chocolateCakePHP.test.core

import com.daveme.chocolateCakePHP.view.template.templateNamesFromExpression
import com.daveme.chocolateCakePHP.view.template.index.TemplateNameContext
import com.daveme.chocolateCakePHP.view.template.index.extractTemplateNames
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.jetbrains.php.lang.PhpFileType
import com.jetbrains.php.lang.psi.elements.FunctionReference

class TemplateNameWalksTest : BasePlatformTestCase() {

    // The names each walk reads from the argument of the last probe() call in [code]:
    private fun names(code: String): Pair<List<String>, List<String>> {
        val file = myFixture.configureByText(PhpFileType.INSTANCE, "<?php\n$code\n")
        val argument = PsiTreeUtil.findChildrenOfType(file, FunctionReference::class.java)
            .last { it.name == "probe" }.parameters.first()
        return templateNamesFromExpression(argument) to extractTemplateNames(argument.node, TemplateNameContext())
    }

    private val cases = listOf(
        "single quoted" to "probe('a');",
        "double quoted" to "probe(\"a\");",
        "escaped quote" to "probe('it\\'s');",
        "escape sequence" to "probe(\"a\\tb\");",
        "ternary" to "probe(\$c ? 'a' : 'b');",
        "short ternary" to "probe(\$c ?: 'b');",
        "null coalescing" to "\$v = 'a'; probe(\$v ?? 'b');",
        "match" to "probe(match (\$x) { 1 => 'a', 2, 3 => 'b', default => 'c' });",
        "match without default" to "probe(match (\$x) { 1 => 'a', 2 => 'b' });",
        "parentheses" to "probe(('a'));",
        "ternary in match" to "probe(match (\$x) { 1 => \$c ? 'a' : 'b', default => ('c') });",
        "variable" to "\$v = 'a'; probe(\$v);",
        "variable assigned in branches" to "if (\$c) { \$v = 'a'; } else { \$v = 'b'; } probe(\$v);",
        "variable assigned twice" to "\$v = 'a'; \$v = 'b'; probe(\$v);",
        "variable assigned after" to "probe(\$v); \$v = 'a';",
        "variable appended to" to "\$v = 'a'; \$v .= 'b'; probe(\$v);",
        "variable of a variable" to "\$a = 'x'; \$b = \$a; probe(\$b);",
        "variable of a ternary of variables" to "\$a = 'x'; \$b = 'y'; \$v = \$c ? \$a : \$b; probe(\$v);",
        "chained assignment" to "\$a = \$b = 'x'; probe(\$a);",
        "assignment cycle" to "\$a = \$b; \$b = \$a; probe(\$a);",
        "self reference" to "\$a = 'y'; \$a = \$a ?: 'x'; probe(\$a);",
        "unassigned variable" to "probe(\$v);",
        "this" to "probe(\$this);",
        "field" to "probe(\$this->name);",
        "call" to "probe(strtolower('A'));",
        "interpolated" to "\$y = \$c ? 'a' : 'b'; probe(\"x_\$y\");",
        "interpolated in braces" to "\$y = \$c ? 'a' : 'b'; probe(\"x_{\$y}\");",
        "interpolated dollar brace" to "\$y = 'a'; probe(\"x_\${y}\");",
        "interpolated field" to "probe(\"x_{\$this->name}\");",
        "interpolated unassigned" to "probe(\"x_\$y\");",
        "interpolated twice" to "\$y = 'a'; probe(\"\$y/\$y\");",
        "interpolated two variables" to "\$y = \$c ? 'a' : 'b'; \$z = \$c ? 'c' : 'd'; probe(\"\$y/\$z\");",
        "concatenation" to "\$y = \$c ? 'a' : 'b'; probe('x_' . \$y);",
        "concatenation of literals" to "probe('a' . 'b');",
        "concatenation of three" to "\$y = 'a'; probe('x/' . \$y . '/z');",
        "concatenation with a ternary" to "probe('x_' . (\$c ? 'a' : 'b'));",
        "concatenation with a comment" to "probe('a' . /* c */ 'b');",
        "concatenation with an interpolated string" to "\$y = 'a'; \$z = 'b'; probe(\"x_\$y\" . \$z);",
        "concatenation ending in a slash" to "probe('a' . '/');",
        "more names than the limit" to
            "\$y = match (\$x) { 1 => 'a', 2 => 'b', 3 => 'c', default => 'd' }; \$z = \$c ? 'e' : (\$d ? 'f' : 'g'); probe(\"\$y/\$z\");",
        "heredoc" to "probe(<<<EOT\nabc\nEOT\n);",
        "nowdoc" to "probe(<<<'EOT'\nabc\nEOT\n);",
        "interpolated heredoc" to "\$y = 'a'; probe(<<<EOT\nx_\$y\nEOT\n);",
        "variable of a heredoc" to "\$v = <<<EOT\nabc\nEOT;\nprobe(\$v);",
        "in a method" to "class C { function m() { \$v = 'a'; probe(\$v); } }",
        "parameter" to "class C { function m(\$v) { probe(\$v); } }",
        "assigned in another method" to "class C { function a() { \$v = 'a'; } function m() { probe(\$v); } }",
        "in a function" to "function f() { \$v = 'a'; probe(\$v); }",
        "assigned outside a closure" to "\$v = 'a'; \$f = function () use (\$v) { probe(\$v); };",
        "assigned in a closure" to "\$f = function () { \$v = 'a'; probe(\$v); };",
        "assigned in an earlier closure" to "\$f = function () { \$v = 'a'; }; probe(\$v);",
        "assigned outside an arrow function" to "\$v = 'a'; \$f = fn () => probe(\$v);",
        "assigned outside a static closure" to "\$v = 'a'; \$f = static function () { probe(\$v); };",
        "in a closure in a method" to "class C { function m() { \$v = 'a'; \$f = function () { \$v = 'b'; }; probe(\$v); } }",
    )

    fun `test the PSI walk and the AST walk read the same names`() {
        val differing = cases.map { (label, code) -> label to names(code) }
            .filter { (_, read) -> read.first != read.second }
            .map { (label, read) -> "$label: PSI ${read.first}, AST ${read.second}" }
        assertEquals("", differing.joinToString("\n"))
    }

    // A short ternary gives its condition when that is truthy. Only the PSI walk reads it:
    fun `test only the PSI walk reads the condition of a short ternary`() {
        assertEquals(listOf("a", "b") to listOf("b"), names("probe('a' ?: 'b');"))
        assertEquals(listOf("a", "b") to listOf("b"), names("\$v = 'a'; probe(\$v ?: 'b');"))
    }
}
