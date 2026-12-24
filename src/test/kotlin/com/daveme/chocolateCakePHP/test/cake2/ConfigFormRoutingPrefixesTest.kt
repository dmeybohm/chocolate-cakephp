package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.ui.ConfigForm
import javax.swing.JTextField

class ConfigFormRoutingPrefixesTest : Cake2BaseTestCase() {
    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake2/app/Config/core.php")
    }

    fun `test form shows the detected prefixes and saves the ones typed`() {
        updateSettings { cakeTwoRoutingPrefixes = "staff, owner" }
        val form = ConfigForm(project)
        val page = form.createComponent()
        val text = labelled(page, "Routing Prefixes") as JTextField
        assertTrue(labelsOf(page).contains("Detected: admin"))
        assertEquals("staff, owner", text.text)
        assertFalse(form.isModified)
        text.text = "staff"
        assertTrue(form.isModified)
        form.apply()
        assertEquals(listOf("staff"), Settings.getInstance(project).cakeTwoRoutingPrefixes)
    }
}
