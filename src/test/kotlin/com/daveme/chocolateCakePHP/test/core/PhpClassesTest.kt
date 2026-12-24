package com.daveme.chocolateCakePHP.test.core

import com.daveme.chocolateCakePHP.core.getAllAncestorTypesFromFQNs
import com.daveme.chocolateCakePHP.test.BaseTestCase
import com.jetbrains.php.PhpIndex

class PhpClassesTest : BaseTestCase() {

    fun `test ancestor types are the class, its parent, its traits and its interfaces`() {
        writeFile("classes/lamps.php", """
            <?php
            interface Switchable {}
            trait Dimming {}
            class Light {}
            class Lamp extends Light implements Switchable {
                use Dimming;
            }
        """.trimIndent())

        val ancestors = PhpIndex.getInstance(project).getAllAncestorTypesFromFQNs(listOf("\\Lamp"))

        assertEquals(listOf("\\Lamp", "\\Light", "\\Dimming", "\\Switchable"), ancestors.map { it.fqn })
    }
}
