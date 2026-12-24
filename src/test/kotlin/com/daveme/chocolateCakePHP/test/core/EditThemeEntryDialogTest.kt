package com.daveme.chocolateCakePHP.test.core

import com.daveme.chocolateCakePHP.core.ThemeConfig
import com.daveme.chocolateCakePHP.test.BaseTestCase
import com.daveme.chocolateCakePHP.ui.EditThemeEntryDialog
import java.util.function.Consumer
import javax.swing.JTextField

class EditThemeEntryDialogTest : BaseTestCase() {

    private val themePath = "Theme Path from composer.json Directory"
    private val assetPath = "Asset Path from Plugin Path"

    fun `test shows the paths of the theme`() {
        val theme = ThemeConfig("app/View/Themed/Blue", "webroot")
        val dialog = disposing(EditThemeEntryDialog(project, "Edit Theme", theme))

        assertEquals(listOf(themePath, assetPath), labelsOf(dialog))
        assertEquals("app/View/Themed/Blue", (labelled(dialog, themePath) as JTextField).text)
        assertEquals("webroot", (labelled(dialog, assetPath) as JTextField).text)
    }

    fun `test ok passes the edited theme to the action`() {
        val dialog = disposing(EditThemeEntryDialog(project, "Edit Theme", ThemeConfig()))
        var accepted: ThemeConfig? = null
        dialog.action = Consumer { accepted = it }

        (labelled(dialog, themePath) as JTextField).text = "themes/Blue"
        (labelled(dialog, assetPath) as JTextField).text = "assets"
        dialog.performOKAction()

        assertEquals(ThemeConfig("themes/Blue", "assets"), accepted)
    }
}
