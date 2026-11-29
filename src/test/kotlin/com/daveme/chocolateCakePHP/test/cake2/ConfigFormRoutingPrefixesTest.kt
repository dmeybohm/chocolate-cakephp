package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.Settings
import com.intellij.openapi.options.Configurable
import com.intellij.openapi.project.Project
import com.intellij.ui.components.fields.ExpandableTextField
import javax.swing.JLabel

// ConfigForm is package-private, so the form and its fields are reached by reflection.
class ConfigFormRoutingPrefixesTest : Cake2BaseTestCase() {
    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake2/app/Config/core.php")
    }

    fun `test form shows the detected prefixes and saves the ones typed`() {
        val settings = Settings.getInstance(project)
        settings.loadState(settings.state.copy(cake2RoutingPrefixes = "staff, owner"))
        val cls = Class.forName("com.daveme.chocolateCakePHP.ConfigForm")
        val ctor = cls.getDeclaredConstructor(Project::class.java).apply { isAccessible = true }
        val form = ctor.newInstance(project) as Configurable
        assertNotNull(form.createComponent())
        fun field(name: String) = cls.getDeclaredField(name).apply { isAccessible = true }.get(form)
        val label = field("cake2RoutingPrefixesDetectedLabel") as JLabel
        val text = field("cake2RoutingPrefixesTextField") as ExpandableTextField
        assertEquals("Detected: admin", label.text)
        assertEquals("staff, owner", text.text)
        assertFalse(form.isModified)
        text.text = "staff"
        assertTrue(form.isModified)
        form.apply()
        assertEquals(listOf("staff"), Settings.getInstance(project).cake2RoutingPrefixes)
    }
}
