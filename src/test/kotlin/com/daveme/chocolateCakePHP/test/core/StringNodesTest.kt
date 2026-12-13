package com.daveme.chocolateCakePHP.test.core

import com.daveme.chocolateCakePHP.isHeredoc
import com.daveme.chocolateCakePHP.isInterpolatedString
import com.daveme.chocolateCakePHP.isString
import com.daveme.chocolateCakePHP.plainStringValue
import com.daveme.chocolateCakePHP.stringLiteralValue
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.jetbrains.php.lang.PhpFileType
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

class StringNodesTest : BasePlatformTestCase() {

    private fun literalOf(expression: String): StringLiteralExpression {
        val file = myFixture.configureByText(PhpFileType.INSTANCE, "<?php\n\$x = $expression;\n")
        return PsiTreeUtil.findChildOfType(file, StringLiteralExpression::class.java)!!
    }

    private fun assertInterpolated(expression: String) {
        val node = literalOf(expression).node
        assertTrue(node.isInterpolatedString())
        assertNull(node.plainStringValue())
        assertNull(node.stringLiteralValue())
    }

    private fun assertPlain(expression: String, value: String) {
        val literal = literalOf(expression)
        val node = literal.node
        assertFalse(node.isInterpolatedString())
        assertEquals(value, node.plainStringValue())
        if (node.isString()) {
            assertEquals(value, node.stringLiteralValue())
        }
        assertEquals("the PSI side reads it the same", literal.contents, node.plainStringValue())
    }

    fun `test a variable in a double-quoted string is interpolated`() {
        assertInterpolated("\"cards/\$type\"")
    }

    fun `test a braced expression in a double-quoted string is interpolated`() {
        assertInterpolated("\"{\$a->b}\"")
    }

    fun `test a variable in a heredoc is interpolated`() {
        assertInterpolated("<<<EOT\nx_\$y\nEOT\n")
    }

    fun `test a heredoc is not a STRING node`() {
        val node = literalOf("<<<EOT\nplain\nEOT\n").node
        assertFalse(node.isString())
        assertTrue(node.isHeredoc())
    }

    fun `test a double-quoted string with escapes only is plain`() {
        assertPlain("\"a\\tb\"", "a\\tb")
        assertPlain("\"cards\\x2Fcard\"", "cards\\x2Fcard")
    }

    fun `test a nowdoc is plain`() {
        assertPlain("<<<'EOT'\nx_\$y\nEOT\n", "x_\$y")
    }

    fun `test a heredoc with no interpolation is plain`() {
        assertPlain("<<<EOT\nplain\nEOT\n", "plain")
    }

    fun `test single and double-quoted strings are plain`() {
        assertPlain("'sidebar'", "sidebar")
        assertPlain("\"sidebar\"", "sidebar")
    }

    fun `test an empty string is plain`() {
        assertPlain("''", "")
        assertPlain("\"\"", "")
    }
}
