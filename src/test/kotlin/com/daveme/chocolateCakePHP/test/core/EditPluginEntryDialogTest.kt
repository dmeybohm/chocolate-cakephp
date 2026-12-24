package com.daveme.chocolateCakePHP.test.core

import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.core.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.core.PluginConfig
import com.daveme.chocolateCakePHP.test.BaseTestCase
import com.daveme.chocolateCakePHP.ui.EditPluginEntryDialog
import com.daveme.chocolateCakePHP.ui.PluginEntry
import java.util.function.Consumer
import javax.swing.JComboBox
import javax.swing.JTextField

class EditPluginEntryDialogTest : BaseTestCase() {

    private val version = "CakePHP Version"
    private val name = "Plugin Name"
    private val namespace = "Plugin Namespace (Optional)"
    private val pluginPath = "Plugin Path from composer.json Directory"
    private val sourcePath = "Source Path from Plugin Path"
    private val assetPath = "Asset Path from Plugin Path"

    private val blog = CakeThreeAndLaterPluginConfig(
        pluginName = "Blog",
        namespace = "\\Blog",
        pluginPath = "plugins/Blog",
        assetPath = "webroot",
        srcPath = "src",
    )
    private val legacyBlog = CakeTwoPluginConfig(
        pluginName = "Blog",
        pluginPath = "app/Plugin/Blog",
        assetPath = "webroot",
    )

    private fun editing(config: PluginConfig): EditPluginEntryDialog =
        disposing(
            EditPluginEntryDialog(project, "Edit Plugin", config, listOf(PluginEntry.fromPluginConfig(config)), 0)
        )

    private fun adding(config: PluginConfig, existing: List<PluginConfig>): EditPluginEntryDialog =
        disposing(
            EditPluginEntryDialog(project, "Edit Plugin", config, existing.map { PluginEntry.fromPluginConfig(it) }, -1)
        )

    private fun EditPluginEntryDialog.field(label: String): JTextField =
        labelled(this, label) as JTextField

    private fun EditPluginEntryDialog.accepted(): PluginConfig? {
        var accepted: PluginConfig? = null
        action = Consumer { accepted = it }
        performOKAction()
        return accepted
    }

    fun `test shows every field of a CakePHP 3 plugin`() {
        val dialog = editing(blog)

        assertEquals(listOf(version, name, namespace, pluginPath, sourcePath, assetPath), labelsOf(dialog))
        assertEquals("CakePHP 3+", (labelled(dialog, version) as JComboBox<*>).selectedItem)
        assertEquals("Blog", dialog.field(name).text)
        assertEquals("\\Blog", dialog.field(namespace).text)
        assertEquals("plugins/Blog", dialog.field(pluginPath).text)
        assertEquals("src", dialog.field(sourcePath).text)
        assertEquals("webroot", dialog.field(assetPath).text)
    }

    fun `test hides the namespace and the source path of a CakePHP 2 plugin`() {
        val dialog = editing(legacyBlog)

        assertEquals(listOf(version, name, pluginPath, assetPath), labelsOf(dialog))
        assertEquals("CakePHP 2", (labelled(dialog, version) as JComboBox<*>).selectedItem)
    }

    fun `test changing the version shows and hides the namespace and the source path`() {
        val dialog = editing(blog)
        val versions = labelled(dialog, version) as JComboBox<*>

        versions.selectedItem = "CakePHP 2"
        assertEquals(listOf(version, name, pluginPath, assetPath), labelsOf(dialog))

        versions.selectedItem = "CakePHP 3+"
        assertEquals(listOf(version, name, namespace, pluginPath, sourcePath, assetPath), labelsOf(dialog))
    }

    fun `test ok passes the edited plugin to the action`() {
        val dialog = editing(blog)

        dialog.field(pluginPath).text = "vendor/acme/blog"

        assertEquals(blog.copy(pluginPath = "vendor/acme/blog"), dialog.accepted())
    }

    fun `test ok passes a CakePHP 2 plugin when that version is chosen`() {
        val dialog = editing(blog)

        (labelled(dialog, version) as JComboBox<*>).selectedItem = "CakePHP 2"
        dialog.field(pluginPath).text = "app/Plugin/Blog"

        assertEquals(legacyBlog, dialog.accepted())
    }

    fun `test a CakePHP 2 plugin without a name is named after its path`() {
        val dialog = editing(legacyBlog)

        dialog.field(name).text = ""

        assertEquals(legacyBlog, dialog.accepted())
    }

    fun `test a CakePHP 2 plugin with neither a name nor a path is not accepted`() {
        val dialog = editing(legacyBlog)

        dialog.field(name).text = ""
        dialog.field(pluginPath).text = ""

        assertNull(dialog.accepted())
    }

    fun `test a plugin named as another one is not accepted`() {
        val dialog = adding(blog.copy(pluginPath = "vendor/acme/blog"), existing = listOf(blog))

        assertNull(dialog.accepted())
    }

    fun `test a plugin keeps its own name when edited`() {
        val dialog = editing(blog)

        assertEquals(blog, dialog.accepted())
    }
}
