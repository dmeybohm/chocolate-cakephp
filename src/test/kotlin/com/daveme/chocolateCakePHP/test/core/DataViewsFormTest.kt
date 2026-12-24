package com.daveme.chocolateCakePHP.test.core

import com.daveme.chocolateCakePHP.core.SettingsState
import com.daveme.chocolateCakePHP.test.BaseTestCase
import com.daveme.chocolateCakePHP.ui.DataViewTableModel
import com.daveme.chocolateCakePHP.ui.DataViewsForm
import javax.swing.JTable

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

        (componentsIn(page, JTable::class.java).single().model as DataViewTableModel).removeRow(0)

        assertEquals(1, rebuildRequestsOf { form.apply() })
    }
}
