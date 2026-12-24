package com.daveme.chocolateCakePHP.test.core

import com.daveme.chocolateCakePHP.cake.MAX_EXPANDED_TEMPLATE_NAMES
import com.daveme.chocolateCakePHP.cake.expandTemplateNames
import junit.framework.TestCase

class ExpandedTemplateNamesTest : TestCase() {

    // A value is its text and where it was written:
    private fun names(vararg parts: List<Pair<String, Int>>) = expandTemplateNames(parts.toList()) { it.first }

    fun `test each combination of the texts is a name`() {
        val expanded = names(listOf("cards/" to 1), listOf("wide" to 2, "narrow" to 3))
        assertEquals(listOf("cards/wide", "cards/narrow"), expanded.map { it.name })
    }

    fun `test values with the same text give one name with each of them`() {
        val expanded = names(listOf("cards/" to 1), listOf("wide" to 2, "wide" to 3))
        assertEquals(listOf("cards/wide"), expanded.map { it.name })
        assertEquals(listOf("cards/" to 1, "wide" to 2, "wide" to 3), expanded.single().values)
    }

    fun `test values with the same text do not give more names than the limit`() {
        val repeated = List(MAX_EXPANDED_TEMPLATE_NAMES + 1) { "a" to it }
        assertEquals(1, names(repeated, repeated, repeated, repeated).size)
    }

    fun `test more texts than the limit give nothing`() {
        val texts = List(MAX_EXPANDED_TEMPLATE_NAMES + 1) { "a$it" to it }
        assertTrue(names(texts).isEmpty())
    }

    fun `test a part with no values gives nothing`() {
        assertTrue(names(listOf("cards/" to 1), emptyList()).isEmpty())
    }

    fun `test a name that is empty or ends in a slash is left out`() {
        val expanded = names(listOf("" to 1, "cards/" to 2), listOf("" to 3, "wide" to 4))
        assertEquals(listOf("wide", "cards/wide"), expanded.map { it.name })
    }
}
