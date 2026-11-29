package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.Settings
import com.intellij.openapi.options.Configurable
import com.intellij.openapi.project.Project
import com.intellij.ui.components.fields.ExpandableTextField
import javax.swing.JLabel
import javax.swing.JTextField

// ConfigForm is package-private, so the form and its fields are reached by reflection.
class ConfigFormRoutingPrefixesTest : Cake2BaseTestCase() {
    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake2/app/Config/core.php")
    }

    private val formClass = Class.forName("com.daveme.chocolateCakePHP.ConfigForm")

    private fun createForm(): Configurable {
        val constructor = formClass.getDeclaredConstructor(Project::class.java).apply { isAccessible = true }
        val form = constructor.newInstance(project) as Configurable
        assertNotNull(form.createComponent())
        return form
    }

    private fun field(form: Configurable, name: String): Any =
        formClass.getDeclaredField(name).apply { isAccessible = true }.get(form)

    private fun detectedLabel(form: Configurable) = field(form, "cake2RoutingPrefixesDetectedLabel") as JLabel

    fun `test form shows the detected prefixes and saves the ones typed`() {
        val settings = Settings.getInstance(project)
        settings.loadState(settings.state.copy(cake2RoutingPrefixes = "staff, owner"))
        val form = createForm()
        val text = field(form, "cake2RoutingPrefixesTextField") as ExpandableTextField
        assertEquals("Detected: admin", detectedLabel(form).text)
        assertEquals("staff, owner", text.text)
        assertFalse(form.isModified)
        text.text = "staff"
        assertTrue(form.isModified)
        form.apply()
        assertEquals(listOf("staff"), Settings.getInstance(project).cake2RoutingPrefixes)
    }

    fun `test detected prefixes follow the app directory field`() {
        val form = createForm()
        val appDirectory = field(form, "cake2AppDirectoryTextField") as JTextField
        appDirectory.text = "missing"
        assertEquals("Detected: none", detectedLabel(form).text)
        form.apply()
        assertEquals("Detected: none", detectedLabel(form).text)
        appDirectory.text = "app"
        assertEquals("Detected: admin", detectedLabel(form).text)
    }
}
