package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.core.ThemeConfig
import com.daveme.chocolateCakePHP.view.template.TemplateGotoDeclarationHandler
import com.intellij.psi.PsiFile

class CellTemplateGotoDeclarationTest : Cake3BaseTestCase() {

    private val blog = "cake3/plugins/Blog/src/Template"
    private val dark = "cake3/plugins/Dark/src/Template"

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake3/src/Controller/AppController.php")
        writeFile("$templatesDirectory/.keep", "")
        writeFile("$blog/.keep", "")
        configurePlugin(CakeThreeAndLaterPluginConfig(pluginName = "Blog", namespace = "\\Blog", pluginPath = "plugins/Blog"))
    }

    private fun targets(file: PsiFile, literal: String): List<String> =
        gotoPathsAt(TemplateGotoDeclarationHandler(), file, literal)

    fun `test a name goes to the template in the cell's directory`() {
        template("Cell/Lamp/compact")
        template("Lamp/compact")
        val file = cell("Lamp", "public function display() { \$this->viewBuilder()->setTemplate('compact'); }")
        assertEquals(listOf("src/Template/Cell/Lamp/compact.ctp"), targets(file, "compact"))
    }

    fun `test a name goes to the template under the template path and in the cell's directory`() {
        template("Gadgets/compact")
        template("Cell/Lamp/compact")
        val file = cell("Lamp", """
            public function display()
            {
                ${'$'}this->viewBuilder()->setTemplatePath('Gadgets');
                ${'$'}this->viewBuilder()->setTemplate('compact');
            }
        """)
        assertEquals(listOf("src/Template/Gadgets/compact.ctp", "src/Template/Cell/Lamp/compact.ctp"), targets(file, "compact"))
    }

    fun `test the path of a chained setTemplatePath goes to the template under it only`() {
        template("Gadgets/compact")
        template("Cell/Lamp/compact")
        val file = cell("Lamp", "public function display() { \$this->viewBuilder()->setTemplatePath('Gadgets')->setTemplate('compact'); }")
        assertEquals(listOf("src/Template/Gadgets/compact.ctp"), targets(file, "Gadgets"))
    }

    fun `test a name in a plugin's cell goes to the plugin's template and the app's`() {
        template("Cell/Gadget/compact", directory = blog)
        template("Cell/Gadget/compact")
        val file = sourceClass("View/Cell/GadgetCell", "public function display() { \$this->viewBuilder()->setTemplate('compact'); }",
            parent = "\\Cake\\View\\Cell", source = "cake3/plugins/Blog/src", namespace = "Blog")
        assertEquals(listOf("plugins/Blog/src/Template/Cell/Gadget/compact.ctp", "src/Template/Cell/Gadget/compact.ctp"), targets(file, "compact"))
    }

    fun `test a name in a nested cell goes to the template in the nested directory`() {
        template("Cell/Admin/Shelf/compact")
        template("Cell/Shelf/compact")
        val file = cell("Admin/Shelf", "public function display() { \$this->viewBuilder()->setTemplate('compact'); }")
        assertEquals(listOf("src/Template/Cell/Admin/Shelf/compact.ctp"), targets(file, "compact"))
    }

    fun `test a prefixed name goes to the template in the cell's directory in the plugin`() {
        template("Cell/Lamp/compact", directory = blog)
        template("compact", directory = blog)
        val file = cell("Lamp", "public function display() { \$this->viewBuilder()->setTemplate('Blog.compact'); }")
        assertEquals(listOf("plugins/Blog/src/Template/Cell/Lamp/compact.ctp"), targets(file, "Blog.compact"))
    }

    fun `test a name with a slash goes to the template under the cell's directory`() {
        template("Cell/Lamp/Sub/viewAll")
        template("Sub/viewAll")
        val file = cell("Lamp", "public function display() { \$this->viewBuilder()->setTemplate('Sub/viewAll'); }")
        assertEquals(listOf("src/Template/Cell/Lamp/Sub/viewAll.ctp"), targets(file, "Sub/viewAll"))
    }

    fun `test a prefixed name with a slash goes to the template under the cell's directory in the plugin`() {
        template("Cell/Lamp/Sub/viewAll", directory = blog)
        template("Sub/viewAll", directory = blog)
        val file = cell("Lamp", "public function display() { \$this->viewBuilder()->setTemplate('Blog.Sub/viewAll'); }")
        assertEquals(listOf("plugins/Blog/src/Template/Cell/Lamp/Sub/viewAll.ctp"), targets(file, "Blog.Sub/viewAll"))
    }

    fun `test a name goes to the app's template and a theme's`() {
        updateSettings { themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/Dark")) }
        template("Cell/Lamp/compact", directory = dark)
        template("Cell/Lamp/compact")
        val file = cell("Lamp", "public function display() { \$this->viewBuilder()->setTemplate('compact'); }")
        assertEquals(listOf("src/Template/Cell/Lamp/compact.ctp", "plugins/Dark/src/Template/Cell/Lamp/compact.ctp"), targets(file, "compact"))
    }

    fun `test a name given to render goes to the template in the cell's directory`() {
        template("Cell/Lamp/compact")
        val file = cell("Lamp", "public function display() { \$this->render('compact'); }")
        assertEquals(listOf("src/Template/Cell/Lamp/compact.ctp"), targets(file, "compact"))
    }

    fun `test a view property assignment goes nowhere`() {
        template("Cell/Lamp/compact")
        template("Cell/Lamp/display")
        val file = cell("Lamp", "public function display() { \$this->view = 'compact'; }")
        assertEmpty(targets(file, "compact"))
    }
}
