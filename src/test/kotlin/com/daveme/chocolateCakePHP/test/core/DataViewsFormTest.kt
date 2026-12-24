package com.daveme.chocolateCakePHP.test.core

import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.SettingsState
import com.daveme.chocolateCakePHP.test.BaseTestCase
import com.daveme.chocolateCakePHP.ui.DataViewsForm
import com.intellij.util.ui.ListTableModel

class DataViewsFormTest : BaseTestCase() {

    private fun SettingsState.jsonAndCsv() {
        autoDetect = false
        cakeThreeOrLaterForceEnabled = true
        dataViewExtensions = listOf("json", "csv")
    }

    fun `test lists the extensions`() {
        resetSettings { jsonAndCsv() }

        val page = DataViewsForm(project).createComponent()

        assertEquals(listOf(listOf(listOf("json"), listOf("csv"))), tablesIn(page))
    }

    fun `test the table does not sort`() {
        resetSettings { jsonAndCsv() }

        val model = tableModelsIn(DataViewsForm(project).createComponent()).single()

        assertFalse(model.isSortable)
        assertNull(model.defaultSortKey)
    }

    fun `test an edited extension is saved`() {
        resetSettings { jsonAndCsv() }
        val form = DataViewsForm(project)
        form.createComponent()

        form.setExtension("xml", 0)
        form.apply()

        assertEquals(listOf("xml", "csv"), Settings.getInstance(project).dataViewExtensions)
    }

    fun `test a later edit leaves the applied settings`() {
        resetSettings { jsonAndCsv() }
        val form = DataViewsForm(project)
        val page = form.createComponent()
        form.apply()

        @Suppress("UNCHECKED_CAST")
        (tableModelsIn(page).single() as ListTableModel<String>).addRow("xml")

        assertEquals(listOf("json", "csv"), Settings.getInstance(project).dataViewExtensions)
        assertTrue(form.isModified)
    }

    fun `test isModified requests no rebuild`() {
        resetSettings { jsonAndCsv() }
        val form = DataViewsForm(project)
        form.createComponent()

        assertEquals(0, rebuildRequestsOf { assertFalse(form.isModified) })
    }

    fun `test apply with nothing changed requests no rebuild`() {
        resetSettings { jsonAndCsv() }
        val form = DataViewsForm(project)
        form.createComponent()

        assertEquals(0, rebuildRequestsOf { form.apply() })
    }

    fun `test a removed extension requests one rebuild`() {
        resetSettings { jsonAndCsv() }
        val form = DataViewsForm(project)
        val page = form.createComponent()

        tableModelsIn(page).single().removeRow(0)

        assertEquals(1, rebuildRequestsOf { form.apply() })
    }
}
