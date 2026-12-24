package com.daveme.chocolateCakePHP.test.cake6

import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.core.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.view.cell.CreateCellChoices
import com.daveme.chocolateCakePHP.view.cell.CreateCellField
import com.daveme.chocolateCakePHP.view.cell.CreateCellProblem
import com.daveme.chocolateCakePHP.view.cell.MissingCell
import com.daveme.chocolateCakePHP.view.cell.MissingCellTemplate
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.MethodReference

class MissingCellTest : Cake6BaseTestCase() {

    private val pluginTemplates = "cake6/vendor/test/test_plugin/templates"

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake6/src6/Controller/AppController.php",
            "cake6/src6/View/AppView.php",
            "cake6/src6/View/Cell/InventoryCell.php",
            "cake6/src6/View/Cell/Admin/ReportCell.php",
            "cake6/vendor/test/test_plugin/src/View/Cell/WidgetCell.php",
        )
    }

    private fun missingCell(file: PsiFile): MissingCell? {
        val call = PsiTreeUtil.findChildrenOfType(file, MethodReference::class.java).first { it.name == "cell" }
        return MissingCell.of(call)
    }

    private fun missingCell(code: String, directory: String = templatesDirectory): MissingCell? =
        missingCell(template("Movie/index", code, directory))

    fun `test an existing app cell is not missing`() {
        assertNull(missingCell("echo \$this->cell('Inventory');"))
    }

    fun `test an existing plugin cell is not missing`() {
        assertNull(missingCell("echo \$this->cell('TestPlugin.Widget');"))
    }

    fun `test a missing app cell goes in the app with its display template`() {
        val cell = missingCell("echo \$this->cell('Gadget');")!!
        assertEquals("\\App\\View\\Cell\\GadgetCell", cell.classFqn)
        assertEquals("App\\View\\Cell", cell.classNamespace)
        assertEquals("GadgetCell", cell.className)
        assertEquals("display", cell.action)
        assertEquals("cake6/src6/View/Cell/GadgetCell.php", cell.classPath)
        assertEquals(listOf(MissingCellTemplate("cake6/templates/cell/Gadget/display.php", false)), cell.templates)
        assertTrue(cell.strictTypes)
    }

    fun `test an action gives the method and its underscored template`() {
        val cell = missingCell("echo \$this->cell('Gadget::showAll');")!!
        assertEquals("showAll", cell.action)
        assertEquals("cake6/src6/View/Cell/GadgetCell.php", cell.classPath)
        assertEquals(listOf(MissingCellTemplate("cake6/templates/cell/Gadget/show_all.php", false)), cell.templates)
    }

    fun `test a chained render gives the rendered template`() {
        val cell = missingCell("echo \$this->cell('Gadget')->render('compact');")!!
        assertEquals(listOf(MissingCellTemplate("cake6/templates/cell/Gadget/compact.php", false)), cell.templates)
    }

    fun `test render through a variable gives the rendered template`() {
        val cell = missingCell("\$cell = \$this->cell('Gadget');\necho \$cell->render('compact');")!!
        assertEquals(listOf(MissingCellTemplate("cake6/templates/cell/Gadget/compact.php", false)), cell.templates)
    }

    fun `test a call rendering two templates gives both`() {
        val cell = missingCell("\$cell = \$this->cell('Gadget');\necho \$cell->render('compact');\necho \$cell;")!!
        assertEquals(
            listOf(
                MissingCellTemplate("cake6/templates/cell/Gadget/compact.php", false),
                MissingCellTemplate("cake6/templates/cell/Gadget/display.php", false),
            ),
            cell.templates
        )
    }

    fun `test a nested cell goes under its path`() {
        val cell = missingCell("echo \$this->cell('Admin/Shelf');")!!
        assertEquals("\\App\\View\\Cell\\Admin\\ShelfCell", cell.classFqn)
        assertEquals("App\\View\\Cell\\Admin", cell.classNamespace)
        assertEquals("cake6/src6/View/Cell/Admin/ShelfCell.php", cell.classPath)
        assertEquals(listOf(MissingCellTemplate("cake6/templates/cell/Admin/Shelf/display.php", false)), cell.templates)
    }

    fun `test a plugin cell goes in its plugin`() {
        val cell = missingCell("echo \$this->cell('TestPlugin.Gadget');")!!
        assertEquals("\\TestPlugin\\View\\Cell\\GadgetCell", cell.classFqn)
        assertEquals("cake6/vendor/test/test_plugin/src/View/Cell/GadgetCell.php", cell.classPath)
        assertEquals(
            listOf(MissingCellTemplate("cake6/vendor/test/test_plugin/templates/cell/Gadget/display.php", false)),
            cell.templates
        )
    }

    fun `test an unprefixed cell called in a plugin's template goes in the app`() {
        val cell = missingCell("echo \$this->cell('Gadget');", directory = pluginTemplates)!!
        assertEquals("\\App\\View\\Cell\\GadgetCell", cell.classFqn)
        assertEquals("cake6/src6/View/Cell/GadgetCell.php", cell.classPath)
        assertEquals(listOf(MissingCellTemplate("cake6/templates/cell/Gadget/display.php", false)), cell.templates)
    }

    fun `test a prefixed cell called in a plugin's template goes in its plugin`() {
        val cell = missingCell("echo \$this->cell('TestPlugin.Gadget');", directory = pluginTemplates)!!
        assertEquals("cake6/vendor/test/test_plugin/src/View/Cell/GadgetCell.php", cell.classPath)
    }

    fun `test an existing template is marked as existing`() {
        template("cell/Gadget/display")
        val cell = missingCell("echo \$this->cell('Gadget');")!!
        assertEquals(listOf(MissingCellTemplate("cake6/templates/cell/Gadget/display.php", true)), cell.templates)
    }

    fun `test a non-literal name is not missing`() {
        assertNull(missingCell("\$name = 'Gadget';\necho \$this->cell(\$name);"))
    }

    fun `test an interpolated name is not missing`() {
        assertNull(missingCell("\$name = 'Gadget';\necho \$this->cell(\"{\$name}Box\");"))
    }

    fun `test an unknown plugin prefix is not missing`() {
        assertNull(missingCell("echo \$this->cell('Nowhere.Gadget');"))
    }

    fun `test an unconfigured plugin with a plugins directory is not missing`() {
        template("element/note", directory = "cake6/plugins/Loose/templates")
        assertNull(missingCell("echo \$this->cell('Loose.Gadget');"))
    }

    fun `test a configured plugin whose directory does not exist is not missing`() {
        configurePlugin(CakeThreeAndLaterPluginConfig(pluginName = "Ghost", namespace = "\\Ghost", pluginPath = "plugins/Ghost"))
        assertNull(missingCell("echo \$this->cell('Ghost.Gadget');"))
    }

    fun `test a plugin configured with a blank namespace is not missing`() {
        template("element/note", directory = "cake6/plugins/Blank/templates")
        configurePlugin(CakeThreeAndLaterPluginConfig(pluginName = "Blank", namespace = "", pluginPath = "plugins/Blank"))
        assertNull(missingCell("echo \$this->cell('Blank.Gadget');"))
    }

    fun `test a plugin configured as a CakePHP 2 plugin is not missing`() {
        template("element/note", directory = "cake6/plugins/Old/templates")
        configurePlugin(CakeTwoPluginConfig(pluginName = "Old", pluginPath = "plugins/Old"))
        assertNull(missingCell("echo \$this->cell('Old.Gadget');"))
    }

    fun `test the default choices create the class and each template that does not exist`() {
        template("cell/Gadget/display")
        val cell = missingCell("\$cell = \$this->cell('Gadget');\necho \$cell->render('compact');\necho \$cell;")!!
        val choices = CreateCellChoices.defaultsOf(cell)
        assertEquals("cake6/src6/View/Cell/GadgetCell.php", choices.classPath)
        assertEquals(listOf(true, false), choices.templates.map { it.create })
        assertEmpty(choices.problems(cell) { false })
    }

    fun `test an edited class path gives a warning`() {
        val cell = missingCell("echo \$this->cell('Gadget');")!!
        val choices = CreateCellChoices.defaultsOf(cell).copy(classPath = "cake6/src6/Gadget.php")
        assertEquals(
            listOf(CreateCellProblem(
                CreateCellField.Class,
                "The class is in namespace App\\View\\Cell, so it may not be loaded from this path",
                isError = false,
            )),
            choices.problems(cell) { false }
        )
    }

    fun `test a class path naming an existing file is an error`() {
        val cell = missingCell("echo \$this->cell('Gadget');")!!
        val choices = CreateCellChoices.defaultsOf(cell)
        val problems = choices.problems(cell) { it == cell.classPath }
        assertEquals(listOf(CreateCellField.Class to true), problems.map { it.field to it.isError })
    }

    fun `test an empty class path is an error`() {
        val cell = missingCell("echo \$this->cell('Gadget');")!!
        val problems = CreateCellChoices.defaultsOf(cell).copy(classPath = " ").problems(cell) { false }
        assertEquals(listOf(CreateCellField.Class to true), problems.map { it.field to it.isError })
    }

    fun `test a checked template path naming an existing file is an error`() {
        val cell = missingCell("echo \$this->cell('Gadget');")!!
        val choices = CreateCellChoices.defaultsOf(cell)
        val existing = "cake6/templates/cell/Gadget/other.php"
        val edited = choices.copy(templates = listOf(choices.templates[0].copy(path = existing)))
        assertEquals(
            listOf(CreateCellField.Template(0) to true),
            edited.problems(cell) { it == existing }.map { it.field to it.isError }
        )
    }

    fun `test an unchecked template path is not checked`() {
        val cell = missingCell("echo \$this->cell('Gadget');")!!
        val choices = CreateCellChoices.defaultsOf(cell)
        val unchecked = choices.copy(templates = listOf(choices.templates[0].copy(path = "", create = false)))
        assertEmpty(unchecked.problems(cell) { false })
    }

    private fun parameters(call: String): List<String> =
        missingCell("\$id = 1;\n\$data = [];\necho \$this->$call;")!!.actionParameters

    fun `test a call without data gives an action without parameters`() {
        assertEmpty(parameters("cell('Gadget')"))
    }

    fun `test keyed data gives a parameter for each key in order`() {
        assertEquals(listOf("\$id", "\$limit"), parameters("cell('Gadget', ['id' => \$id, 'limit' => 5])"))
    }

    fun `test positional data gives parameters named by their variables`() {
        assertEquals(listOf("\$id", "\$arg2"), parameters("cell('Gadget', [\$id, 5])"))
    }

    fun `test data that is not an array literal gives a variadic parameter`() {
        assertEquals(listOf("...\$args"), parameters("cell('Gadget', \$data)"))
    }

    fun `test a key that is not a variable name gives a variadic parameter`() {
        assertEquals(listOf("...\$args"), parameters("cell('Gadget', ['my-id' => 1])"))
        assertEquals(listOf("...\$args"), parameters("cell('Gadget', ['this' => 1])"))
    }

    fun `test a repeated name gives a variadic parameter`() {
        assertEquals(listOf("...\$args"), parameters("cell('Gadget', [\$id, \$id])"))
    }

    fun `test a name and action that are identifiers can be created`() {
        assertTrue(missingCell("echo \$this->cell('Admin/Shelf::showAll');")!!.canCreate)
    }

    fun `test an action that is not an identifier cannot be created`() {
        assertFalse(missingCell("echo \$this->cell('Gadget::show-all');")!!.canCreate)
    }

    fun `test a name that is not an identifier cannot be created`() {
        assertFalse(missingCell("echo \$this->cell('Gad-get');")!!.canCreate)
    }

    fun `test an action named like a framework cell method cannot be created`() {
        assertFalse(missingCell("echo \$this->cell('Gadget::render');")!!.canCreate)
        assertFalse(missingCell("echo \$this->cell('Gadget::ViewBuilder');")!!.canCreate)
    }
}
