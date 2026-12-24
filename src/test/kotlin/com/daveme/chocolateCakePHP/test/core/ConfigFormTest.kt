package com.daveme.chocolateCakePHP.test.core

import com.daveme.chocolateCakePHP.core.DEFAULT_COMPOSER_JSON_PATH
import com.daveme.chocolateCakePHP.test.BaseTestCase
import com.daveme.chocolateCakePHP.ui.ConfigForm
import javax.swing.JButton
import javax.swing.JCheckBox
import javax.swing.JComboBox
import javax.swing.JComponent
import javax.swing.JTextField

class ConfigFormTest : BaseTestCase() {

    private val forceCakeThree = "Force enable CakePHP 3+ for this project"
    private val forceCakeTwo = "Force enable CakePHP 2 for this project"
    private val autoDetect = "Auto-detect CakePHP from composer.json"

    private fun page(): JComponent = ConfigForm(project).createComponent()

    private fun JComponent.checkBox(text: String): JCheckBox =
        componentsIn(this, JCheckBox::class.java).single { it.text == text }

    private fun JComponent.field(label: String): JTextField =
        labelled(this, label) as JTextField

    fun `test shows the settings`() {
        resetSettings {
            autoDetect = false
            cakeThreeOrLaterForceEnabled = true
            cakeTwoForceEnabled = true
            composerJsonPath = "app/composer.json"
            appNamespace = "\\Shop"
            cakeMajorVersion = 4
            cakeTwoRoutingPrefixes = "admin, manager"
        }

        val page = page()

        assertEquals("app/composer.json", page.field("composer.json").text)
        assertEquals("\\Shop", page.field("App Namespace").text)
        assertEquals(4, (labelled(page, "CakePHP Version") as JComboBox<*>).selectedItem)
        assertEquals("admin, manager", page.field("Routing Prefixes").text)
        assertFalse(page.checkBox(autoDetect).isSelected)
        assertTrue(page.checkBox(forceCakeThree).isSelected)
        assertTrue(page.checkBox(forceCakeTwo).isSelected)
    }

    fun `test auto-detect shows the CakePHP 3 settings without letting them be edited`() {
        resetSettings { autoDetect = true }

        val page = page()

        assertFalse(page.field("App Namespace").isEnabled)
        assertTrue(labelled(page, "CakePHP Version")!!.isEnabled)
        assertTrue(labelsOf(page).contains("Routing Prefixes"))
    }

    fun `test hides the settings of both versions when neither is auto-detected nor forced`() {
        resetSettings { autoDetect = false }

        val labels = labelsOf(page())

        assertFalse(labels.contains("App Namespace"))
        assertFalse(labels.contains("CakePHP Version"))
        assertFalse(labels.contains("Routing Prefixes"))
    }

    fun `test forcing CakePHP 3 shows its settings and lets them be edited`() {
        resetSettings { autoDetect = false }
        val page = page()

        page.checkBox(forceCakeThree).doClick()

        assertTrue(page.field("App Namespace").isEnabled)
        assertTrue(labelsOf(page).contains("CakePHP Version"))
        assertFalse(labelsOf(page).contains("Routing Prefixes"))
    }

    fun `test forcing CakePHP 2 shows its settings`() {
        resetSettings { autoDetect = false }
        val page = page()

        page.checkBox(forceCakeTwo).doClick()

        assertTrue(labelsOf(page).contains("Routing Prefixes"))
        assertFalse(labelsOf(page).contains("App Namespace"))
    }

    fun `test turning auto-detect off hides the settings again`() {
        resetSettings { autoDetect = true }
        val page = page()

        page.checkBox(autoDetect).doClick()

        assertFalse(labelsOf(page).contains("App Namespace"))
        assertFalse(labelsOf(page).contains("Routing Prefixes"))
    }

    fun `test the default button restores the default`() {
        resetSettings { composerJsonPath = "app/composer.json" }
        val page = page()

        componentsIn(page, JButton::class.java).first().doClick()

        assertEquals(DEFAULT_COMPOSER_JSON_PATH, page.field("composer.json").text)
    }

    fun `test isModified requests no rebuild`() {
        resetSettings { autoDetect = false; cakeThreeOrLaterForceEnabled = true }
        val form = ConfigForm(project)
        form.createComponent()

        assertEquals(0, rebuildRequestsOf { assertFalse(form.isModified) })
    }

    fun `test apply with nothing changed requests no rebuild`() {
        resetSettings { autoDetect = false; cakeThreeOrLaterForceEnabled = true }
        val form = ConfigForm(project)
        form.createComponent()

        assertEquals(0, rebuildRequestsOf { form.apply() })
    }

    fun `test a changed namespace requests one rebuild`() {
        resetSettings { autoDetect = false; cakeThreeOrLaterForceEnabled = true }
        val form = ConfigForm(project)
        val page = form.createComponent()

        page.field("App Namespace").text = "\\Other"

        assertEquals(1, rebuildRequestsOf { form.apply() })
    }

    fun `test a changed major version requests one rebuild`() {
        resetSettings { autoDetect = false; cakeThreeOrLaterForceEnabled = true; cakeMajorVersion = 5 }
        val form = ConfigForm(project)
        val page = form.createComponent()

        (labelled(page, "CakePHP Version") as JComboBox<*>).selectedItem = 4

        assertEquals(1, rebuildRequestsOf { form.apply() })
    }
}
