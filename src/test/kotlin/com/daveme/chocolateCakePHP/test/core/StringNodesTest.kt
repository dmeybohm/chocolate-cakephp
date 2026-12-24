package com.daveme.chocolateCakePHP.test.core

import com.daveme.chocolateCakePHP.core.StringPart
import com.daveme.chocolateCakePHP.core.concatenationOperands
import com.daveme.chocolateCakePHP.core.isConcatenation
import com.daveme.chocolateCakePHP.core.isHeredoc
import com.daveme.chocolateCakePHP.core.isInterpolatedString
import com.daveme.chocolateCakePHP.core.isString
import com.daveme.chocolateCakePHP.core.isTernaryExpression
import com.daveme.chocolateCakePHP.core.joinedParts
import com.daveme.chocolateCakePHP.core.plainStringValue
import com.daveme.chocolateCakePHP.core.stringLiteralValue
import com.daveme.chocolateCakePHP.core.stringParts
import com.intellij.lang.ASTNode
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.jetbrains.php.lang.PhpFileType
import com.jetbrains.php.lang.psi.elements.AssignmentExpression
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

    // Text parts as "text", a plain variable hole as "$name" and any other hole as "?":
    private fun partsOf(expression: String): List<String>? =
        literalOf(expression).node.stringParts()?.map { part ->
            when (part) {
                is StringPart.Text -> "\"${part.text}\""
                is StringPart.Hole -> part.variableName?.let { "\$$it" } ?: "?"
            }
        }

    fun `test the parts of a plain variable hole`() {
        assertEquals(listOf("\"cards/\"", "\$type"), partsOf("\"cards/\$type\""))
    }

    fun `test a braced variable is a plain variable hole`() {
        assertEquals(listOf("\"cards/\"", "\$type"), partsOf("\"cards/{\$type}\""))
        assertEquals(listOf("\"cards/\"", "\$type"), partsOf("\"cards/\${type}\""))
    }

    fun `test a hole of another expression is not a plain variable`() {
        assertEquals(listOf("\"cards/\"", "?"), partsOf("\"cards/\$card[0]\""))
        assertEquals(listOf("\"cards/\"", "?"), partsOf("\"cards/\$card->type\""))
        assertEquals(listOf("\"cards/\"", "?"), partsOf("\"cards/{\$card->type}\""))
        assertEquals(listOf("\"cards/\"", "?"), partsOf("\"cards/{\$this->type()}\""))
    }

    fun `test two holes with text between them`() {
        assertEquals(listOf("\$a", "\"/\"", "\$b"), partsOf("\"\$a/\$b\""))
    }

    fun `test a hole without braces takes the longest variable name`() {
        assertEquals(listOf("\$type_card"), partsOf("\"\$type_card\""))
        assertEquals(listOf("\$type", "\"-card\""), partsOf("\"\$type-card\""))
        assertEquals(listOf("\$plugin", "\".card\""), partsOf("\"\$plugin.card\""))
    }

    fun `test braces that do not delimit a hole are text`() {
        assertEquals(listOf("\"cards/\\{\"", "\$type", "\"}\""), partsOf("\"cards/\\{\$type}\""))
        assertEquals(listOf("\"cards/{ \"", "\$type", "\"}\""), partsOf("\"cards/{ \$type}\""))
    }

    fun `test the parts of a heredoc leave out its line breaks`() {
        assertEquals(listOf("\"cards/\"", "\$type"), partsOf("<<<EOT\ncards/\$type\nEOT\n"))
    }

    fun `test a plain string is one text part`() {
        assertEquals(listOf("\"sidebar\""), partsOf("'sidebar'"))
        assertEquals(listOf("\"a\\tb\""), partsOf("\"a\\tb\""))
        assertEquals(emptyList<String>(), partsOf("''"))
    }

    private fun valueOf(expression: String): ASTNode {
        val file = myFixture.configureByText(PhpFileType.INSTANCE, "<?php\n\$x = $expression;\n")
        return PsiTreeUtil.findChildOfType(file, AssignmentExpression::class.java)!!.value!!.node
    }

    fun `test the operands of a concatenation`() {
        val node = valueOf("'cards/' . \$type")
        assertTrue(node.isConcatenation())
        assertEquals(listOf("'cards/'", "\$type"), node.concatenationOperands().map { it.text })
    }

    fun `test a nested concatenation gives its operands in place`() {
        val node = valueOf("'cards/' . \$type . '/row'")
        assertEquals(listOf("'cards/'", "\$type", "'/row'"), node.concatenationOperands().map { it.text })
    }

    fun `test a parenthesized operand is one operand`() {
        val node = valueOf("'cards/' . (\$wide ? 'wide' : 'narrow')")
        assertEquals(listOf("'cards/'", "(\$wide ? 'wide' : 'narrow')"), node.concatenationOperands().map { it.text })
    }

    private fun joinedPartsOf(expression: String): List<String>? =
        valueOf(expression).joinedParts()?.map { part ->
            when (part) {
                is StringPart.Text -> "\"${part.text}\""
                is StringPart.Hole -> part.node.text
            }
        }

    fun `test an interpolated string and a concatenation are joined from the same parts`() {
        assertEquals(listOf("\"cards/\"", "\$type"), joinedPartsOf("\"cards/\$type\""))
        assertEquals(listOf("'cards/'", "\$type"), joinedPartsOf("'cards/' . \$type"))
    }

    fun `test a string with a hole that is not a plain variable has no joined parts`() {
        assertNull(joinedPartsOf("\"cards/\$card->type\""))
    }

    fun `test a variable in it twice has no joined parts`() {
        assertNull(joinedPartsOf("\"cards/\$type/\$type\""))
        assertNull(joinedPartsOf("\$type . '/' . \$type"))
        assertNull(joinedPartsOf("\"cards/\$type\" . \"/\$type\""))
        assertNull(joinedPartsOf("\"cards/\$type\" . (\$type ? 'a' : 'b')"))
        assertNotNull(joinedPartsOf("\$type . '/' . \$other"))
    }

    fun `test a plain string has no joined parts`() {
        assertNull(joinedPartsOf("'sidebar'"))
    }

    fun `test a concatenation before a ternary is its condition`() {
        val node = valueOf("'cards/' . \$wide ? 'a' : 'b'")
        assertTrue(node.isTernaryExpression())
    }
}
