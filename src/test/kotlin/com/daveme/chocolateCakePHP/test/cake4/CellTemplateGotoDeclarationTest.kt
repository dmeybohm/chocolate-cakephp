package com.daveme.chocolateCakePHP.test.cake4

import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.core.ThemeConfig
import com.daveme.chocolateCakePHP.view.template.TemplateGotoDeclarationHandler
import com.intellij.psi.PsiFile

class CellTemplateGotoDeclarationTest : Cake4BaseTestCase() {

    private val blog = "cake4/plugins/Blog/templates"
    private val dark = "cake4/plugins/Dark/templates"

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake4/src4/Controller/AppController.php")
        writeFile("$templatesDirectory/.keep", "")
        writeFile("$blog/.keep", "")
        configurePlugin(CakeThreeAndLaterPluginConfig(pluginName = "Blog", namespace = "\\Blog", pluginPath = "plugins/Blog"))
    }

    private fun targets(file: PsiFile, literal: String): List<String> =
        gotoPathsAt(TemplateGotoDeclarationHandler(), file, literal)

    fun `test a name goes to the template in the cell's directory`() {
        template("cell/Lamp/compact")
        template("Lamp/compact")
        val file = cell("Lamp", "public function display() { \$this->viewBuilder()->setTemplate('compact'); }")
        assertEquals(listOf("templates/cell/Lamp/compact.php"), targets(file, "compact"))
    }

    fun `test a name goes to the template under the template path and in the cell's directory`() {
        template("Gadgets/compact")
        template("cell/Lamp/compact")
        val file = cell("Lamp", """
            public function display()
            {
                ${'$'}this->viewBuilder()->setTemplatePath('Gadgets');
                ${'$'}this->viewBuilder()->setTemplate('compact');
            }
        """)
        assertEquals(listOf("templates/Gadgets/compact.php", "templates/cell/Lamp/compact.php"), targets(file, "compact"))
    }

    fun `test the path of a chained setTemplatePath goes to the template under it only`() {
        template("Gadgets/compact")
        template("cell/Lamp/compact")
        val file = cell("Lamp", "public function display() { \$this->viewBuilder()->setTemplatePath('Gadgets')->setTemplate('compact'); }")
        assertEquals(listOf("templates/Gadgets/compact.php"), targets(file, "Gadgets"))
    }

    fun `test a name in a plugin's cell goes to the plugin's template and the app's`() {
        template("cell/Gadget/compact", directory = blog)
        template("cell/Gadget/compact")
        val file = sourceClass("View/Cell/GadgetCell", "public function display() { \$this->viewBuilder()->setTemplate('compact'); }",
            parent = "\\Cake\\View\\Cell", source = "cake4/plugins/Blog/src", namespace = "Blog")
        assertEquals(listOf("plugins/Blog/templates/cell/Gadget/compact.php", "templates/cell/Gadget/compact.php"), targets(file, "compact"))
    }

    fun `test a name in a nested cell goes to the template in the nested directory`() {
        template("cell/Admin/Shelf/compact")
        template("cell/Shelf/compact")
        val file = cell("Admin/Shelf", "public function display() { \$this->viewBuilder()->setTemplate('compact'); }")
        assertEquals(listOf("templates/cell/Admin/Shelf/compact.php"), targets(file, "compact"))
    }

    fun `test a prefixed name goes to the template in the cell's directory in the plugin`() {
        template("cell/Lamp/compact", directory = blog)
        template("compact", directory = blog)
        val file = cell("Lamp", "public function display() { \$this->viewBuilder()->setTemplate('Blog.compact'); }")
        assertEquals(listOf("plugins/Blog/templates/cell/Lamp/compact.php"), targets(file, "Blog.compact"))
    }

    fun `test a name with a slash goes to the template under the cell's directory`() {
        template("cell/Lamp/Sub/viewAll")
        template("Sub/viewAll")
        val file = cell("Lamp", "public function display() { \$this->viewBuilder()->setTemplate('Sub/viewAll'); }")
        assertEquals(listOf("templates/cell/Lamp/Sub/viewAll.php"), targets(file, "Sub/viewAll"))
    }

    fun `test a prefixed name with a slash goes to the template under the cell's directory in the plugin`() {
        template("cell/Lamp/Sub/viewAll", directory = blog)
        template("Sub/viewAll", directory = blog)
        val file = cell("Lamp", "public function display() { \$this->viewBuilder()->setTemplate('Blog.Sub/viewAll'); }")
        assertEquals(listOf("plugins/Blog/templates/cell/Lamp/Sub/viewAll.php"), targets(file, "Blog.Sub/viewAll"))
    }

    fun `test a name goes to the app's template and a theme's`() {
        updateSettings { themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/Dark")) }
        template("cell/Lamp/compact", directory = dark)
        template("cell/Lamp/compact")
        val file = cell("Lamp", "public function display() { \$this->viewBuilder()->setTemplate('compact'); }")
        assertEquals(listOf("templates/cell/Lamp/compact.php", "plugins/Dark/templates/cell/Lamp/compact.php"), targets(file, "compact"))
    }

    fun `test a name given to render goes to the template in the cell's directory`() {
        template("cell/Lamp/compact")
        val file = cell("Lamp", "public function display() { \$this->render('compact'); }")
        assertEquals(listOf("templates/cell/Lamp/compact.php"), targets(file, "compact"))
    }

    fun `test a view property assignment goes nowhere`() {
        template("cell/Lamp/compact")
        template("cell/Lamp/display")
        val file = cell("Lamp", "public function display() { \$this->view = 'compact'; }")
        assertEmpty(targets(file, "compact"))
    }
}
