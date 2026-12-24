package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.core.ThemeConfig
import com.daveme.chocolateCakePHP.view.template.MissingViewFile
import com.daveme.chocolateCakePHP.view.template.MissingViewFileInspection
import com.intellij.codeInspection.InspectionManager
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil

class MissingViewFileInspectionTest : Cake3BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake3/src/Controller/AppController.php")
        // A controller's templates are looked for only in a templates directory that exists:
        writeFile("$templatesDirectory/.keep", "")
        myFixture.enableInspections(MissingViewFileInspection())
    }

    private fun warnings(file: PsiFile) = highlights(file, HighlightSeverity.WEAK_WARNING, "View file")

    private fun warned(file: PsiFile): List<String> = warnings(file).map { it.first }

    private fun movieController(body: String) = controller("Movie", body = body)

    // View files

    fun `test a missing element is highlighted`() {
        assertEquals(
            listOf("'sidebar'" to "View file 'Element/sidebar.ctp' not found"),
            warnings(template("Movie/index", "echo \$this->element('sidebar');"))
        )
    }

    fun `test an existing element is not highlighted`() {
        template("Element/sidebar")
        assertEmpty(warned(template("Movie/index", "echo \$this->element('sidebar');")))
    }

    fun `test a missing render in a template is highlighted`() {
        assertEquals(
            listOf("'other'" to "View file 'Movie/other.ctp' not found"),
            warnings(template("Movie/index", "echo \$this->render('other');"))
        )
    }

    fun `test an existing render in a template is not highlighted`() {
        template("Movie/other")
        assertEmpty(warned(template("Movie/index", "echo \$this->render('other');")))
    }

    fun `test nothing is highlighted when the plugin is disabled`() {
        updateSettings {
            autoDetect = false
            cakeThreeOrLaterForceEnabled = false
            cakeTwoForceEnabled = false
        }
        assertEmpty(warned(template("Movie/index", "echo \$this->element('sidebar');")))
    }

    fun `test only the missing branch of a ternary is highlighted`() {
        template("Element/sidebar")
        val file = template("Movie/index", "echo \$this->element(\$wide ? 'sidebar' : 'footer');")
        assertEquals(listOf("'footer'"), warned(file))
    }

    fun `test a name assigned to a variable is highlighted in the assignment`() {
        val file = template("Movie/index", "\$name = 'sidebar';\necho \$this->element(\$name);")
        assertEquals(listOf("'sidebar'" to "View file 'Element/sidebar.ctp' not found"), warnings(file))
    }

    fun `test a name a later assignment replaces is not highlighted`() {
        val file = template("Movie/index", "\$name = 'old';\n\$name = 'sidebar';\necho \$this->element(\$name);")
        assertEquals(listOf("'sidebar'"), warned(file))
    }

    fun `test the names of both branches of an if are highlighted`() {
        val file = template("Movie/index",
            "if (\$wide) {\n    \$name = 'wide';\n} else {\n    \$name = 'narrow';\n}\necho \$this->element(\$name);")
        assertEquals(listOf("'wide'", "'narrow'"), warned(file))
    }

    fun `test a name assigned in an if before the use is highlighted with the earlier one`() {
        val file = template("Movie/index",
            "\$name = 'narrow';\nif (\$wide) {\n    \$name = 'wide';\n}\necho \$this->element(\$name);")
        assertEquals(listOf("'narrow'", "'wide'"), warned(file))
    }

    fun `test a name through a chain of variables is highlighted`() {
        val file = template("Movie/index", "\$a = 'sidebar';\n\$b = \$a;\necho \$this->element(\$b);")
        assertEquals(listOf("'sidebar'"), warned(file))
    }

    fun `test a variable with a compound assignment is not highlighted`() {
        assertEmpty(warned(template("Movie/index", "\$name = 'side';\n\$name .= \$suffix;\necho \$this->element(\$name);")))
    }

    fun `test a variable assigned in a foreach is not highlighted`() {
        assertEmpty(warned(template("Movie/index",
            "\$name = 'sidebar';\nforeach (\$names as \$name) {\n    echo \$this->element(\$name);\n}")))
    }

    fun `test a variable assigned again later in a loop is not highlighted`() {
        assertEmpty(warned(template("Movie/index",
            "\$name = 'sidebar';\nwhile (\$more) {\n    echo \$this->element(\$name);\n    \$name = next();\n}")))
    }

    fun `test a variable passed by reference is not highlighted`() {
        assertEmpty(warned(template("Movie/index", "\$name = 'sidebar';\nchoose(\$name);\necho \$this->element(\$name);")))
    }

    fun `test a name used by two calls is highlighted once`() {
        val file = template("Movie/index", "\$name = 'sidebar';\necho \$this->element(\$name);\necho \$this->element(\$name);")
        assertEquals(listOf("'sidebar'"), warned(file))
    }

    fun `test a name used by two calls naming different files is highlighted for each`() {
        val file = template("Movie/index", "\$name = 'missing';\necho \$this->element(\$name);\necho \$this->render(\$name);")
        val warnings = warnings(file)
        assertEquals(2, warnings.size)
        assertEquals(
            setOf(
                "'missing'" to "View file 'Element/missing.ctp' not found",
                "'missing'" to "View file 'Movie/missing.ctp' not found",
            ),
            warnings.toSet()
        )
    }

    fun `test the fix for the second file a shared name names creates that file`() {
        applyFix(template("Movie/index", "\$name = 'miss<caret>ing';\necho \$this->element(\$name);\necho \$this->render(\$name);"),
            "Create view file 'Movie/missing.ctp'")
        assertNotNull(textOf("cake3/src/Template/Movie/missing.ctp"))
        assertNull(textOf("cake3/src/Template/Element/missing.ctp"))
    }

    fun `test a parameter is not highlighted`() {
        assertEmpty(warned(controller("Movie", members = "public function index(\$name = 'missing') { \$this->render(\$name); }")))
    }

    fun `test a name assigned to a variable in a controller is highlighted`() {
        assertEquals(listOf("'missing'"), warned(movieController("\$view = 'missing';\n\$this->render(\$view);")))
    }

    fun `test a concatenated name is not highlighted`() {
        assertEmpty(warned(template("Movie/index", "echo \$this->element(\$dir . 'sidebar');")))
    }

    fun `test an element with ignoreMissing is not highlighted`() {
        assertEmpty(warned(template("Movie/index", "echo \$this->element('sidebar', [], ['ignoreMissing' => true]);")))
    }

    fun `test an element with ignoreMissing false is highlighted`() {
        assertEquals(
            listOf("'sidebar'"),
            warned(template("Movie/index", "echo \$this->element('sidebar', [], ['ignoreMissing' => false]);"))
        )
    }

    fun `test an element with the plugin option is not highlighted`() {
        assertEmpty(warned(template("Movie/index", "echo \$this->element('sidebar', [], ['plugin' => false]);")))
    }

    fun `test an element with an option key that is not a literal is not highlighted`() {
        assertEmpty(warned(template("Movie/index", "echo \$this->element('sidebar', [], [\$key => true]);")))
    }

    fun `test an interpolated name is not highlighted`() {
        assertEmpty(warned(template("Movie/index", "echo \$this->element(\"cards/\$type\");")))
    }

    fun `test an element with options that are not an array literal is not highlighted`() {
        assertEmpty(warned(template("Movie/index", "echo \$this->element('sidebar', [], \$options);")))
    }

    fun `test a dotted prefix naming no configured plugin is not highlighted`() {
        assertEmpty(warned(template("Movie/index", "echo \$this->element('DebugKit.toolbar');")))
    }

    fun `test a missing element of a configured plugin is highlighted`() {
        configurePlugin(CakeThreeAndLaterPluginConfig(pluginName = "Blog", namespace = "\\Blog", pluginPath = "plugins/Blog"))
        writeFile("cake3/plugins/Blog/src/Template/Element/.keep", "")
        assertEquals(listOf("'Blog.sidebar'"), warned(template("Movie/index", "echo \$this->element('Blog.sidebar');")))
    }

    fun `test an element only a configured theme has is not highlighted`() {
        updateSettings { themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/MyTheme")) }
        template("Element/sidebar", directory = "cake3/plugins/MyTheme/src/Template")
        assertEmpty(warned(template("Movie/index", "echo \$this->element('sidebar');")))
    }

    fun `test an element in the framework's templates is not highlighted`() {
        assertEmpty(warned(template("Movie/index", "echo \$this->element('plugin_class_error');")))
    }

    fun `test an element under the routing prefix is not highlighted`() {
        template("Admin/Element/box")
        assertEmpty(warned(template("Admin/Widgets/index", "echo \$this->element('box');")))
    }

    fun `test a relative render in an element is not highlighted`() {
        assertEmpty(warned(template("Element/sidebar", "echo \$this->render('other');")))
    }

    fun `test an element only in a data view subdirectory is highlighted`() {
        template("Element/json/box")
        assertEquals(listOf("'box'"), warned(template("Movie/index", "echo \$this->element('box');")))
    }

    fun `test a render in a data view template finds the template beside it`() {
        template("Movie/json/export")
        assertEmpty(warned(template("Movie/json/index", "echo \$this->render('export');")))
    }

    // Controllers and cells

    fun `test a missing render in a controller is highlighted`() {
        assertEquals(
            listOf("'missing'" to "View file 'Movie/missing.ctp' not found"),
            warnings(movieController("\$this->render('missing');"))
        )
    }

    fun `test an existing render in a controller is not highlighted`() {
        template("Movie/other")
        assertEmpty(warned(movieController("\$this->render('other');")))
    }

    fun `test a missing setTemplate in a controller is highlighted`() {
        assertEquals(
            listOf("'missing'" to "View file 'Movie/missing.ctp' not found"),
            warnings(movieController("\$this->viewBuilder()->setTemplate('missing');"))
        )
    }

    fun `test a render of a template only a data view has is not highlighted`() {
        template("Movie/json/export")
        assertEmpty(warned(movieController("\$this->render('export');")))
    }

    fun `test a setTemplate under a template path is looked for under it`() {
        template("Shared/missing")
        assertEmpty(warned(movieController("\$this->viewBuilder()->setTemplatePath('Shared')->setTemplate('missing');")))
    }

    // Several template paths

    private fun createPathsOf(file: PsiFile, name: String): List<String> {
        configure(file)
        return MissingViewFile.of(literal(file, name))!!.createActions()
            .map { it.destinationPath.substringAfter("cake3/src/Template/") }
    }

    fun `test a setTemplate after two template paths is looked for under the last`() {
        val file = movieController(
            "\$this->viewBuilder()->setTemplatePath('A');\n" +
                "\$this->viewBuilder()->setTemplatePath('B');\n" +
                "\$this->viewBuilder()->setTemplate('x');"
        )
        assertEquals(listOf("'x'" to "View file 'B/x.ctp' not found"), warnings(file))
        assertEquals(listOf("B/x.ctp", "A/x.ctp", "Movie/x.ctp"), createPathsOf(file, "x"))
    }

    fun `test a setTemplate before the last of two template paths is looked for under the last`() {
        val file = movieController(
            "\$this->viewBuilder()->setTemplatePath('A');\n" +
                "\$this->viewBuilder()->setTemplate('x');\n" +
                "\$this->viewBuilder()->setTemplatePath('B');"
        )
        assertEquals(listOf("'x'" to "View file 'B/x.ctp' not found"), warnings(file))
        assertEquals(listOf("B/x.ctp", "A/x.ctp", "Movie/x.ctp"), createPathsOf(file, "x"))
    }

    fun `test a setTemplate chained after two template paths is looked for under the last`() {
        val file = movieController("\$this->viewBuilder()->setTemplatePath('A')->setTemplatePath('B')->setTemplate('x');")
        assertEquals(listOf("'x'" to "View file 'B/x.ctp' not found"), warnings(file))
        assertEquals(listOf("B/x.ctp", "A/x.ctp", "Movie/x.ctp"), createPathsOf(file, "x"))
    }

    fun `test a render between two template paths is looked for under the first`() {
        val file = movieController(
            "\$this->viewBuilder()->setTemplatePath('A');\n" +
                "\$this->render('x');\n" +
                "\$this->viewBuilder()->setTemplatePath('B');"
        )
        assertEquals(listOf("'x'" to "View file 'A/x.ctp' not found"), warnings(file))
    }

    fun `test a name rendered and set as the template between two paths is highlighted for each file`() {
        val body = { name: String ->
            "\$name = '$name';\n" +
                "\$this->viewBuilder()->setTemplatePath('A');\n" +
                "if (\$quick) { \$this->render(\$name); }\n" +
                "\$this->viewBuilder()->setTemplatePath('B');\n" +
                "\$this->viewBuilder()->setTemplate(\$name);"
        }
        assertEquals(
            setOf("'x'" to "View file 'A/x.ctp' not found", "'x'" to "View file 'B/x.ctp' not found"),
            warnings(movieController(body("x"))).toSet()
        )
        applyFix(movieController(body("<caret>x")), "Create view file 'B/x.ctp'")
        assertNotNull(textOf("cake3/src/Template/B/x.ctp"))
        assertNull(textOf("cake3/src/Template/A/x.ctp"))
    }

    fun `test a template path set again is the last`() {
        val file = movieController(
            "\$this->viewBuilder()->setTemplatePath('A');\n" +
                "\$this->viewBuilder()->setTemplatePath('B');\n" +
                "\$this->viewBuilder()->setTemplatePath('A');\n" +
                "\$this->viewBuilder()->setTemplate('x');"
        )
        assertEquals(listOf("'x'" to "View file 'A/x.ctp' not found"), warnings(file))
        assertEquals(listOf("A/x.ctp", "B/x.ctp", "Movie/x.ctp"), createPathsOf(file, "x"))
    }

    fun `test a template under an earlier path hides a missing one under the last`() {
        template("A/x")
        assertEmpty(warned(movieController(
            "\$this->viewBuilder()->setTemplatePath('A');\n" +
                "\$this->viewBuilder()->setTemplatePath('B');\n" +
                "\$this->viewBuilder()->setTemplate('x');"
        )))
    }

    fun `test the paths of a ternary template path keep their order`() {
        val file = movieController(
            "\$this->viewBuilder()->setTemplatePath(\$wide ? 'A' : 'B');\n" +
                "\$this->viewBuilder()->setTemplate('x');"
        )
        assertEquals(listOf("'x'" to "View file 'A/x.ctp' not found"), warnings(file))
        assertEquals(listOf("A/x.ctp", "B/x.ctp", "Movie/x.ctp"), createPathsOf(file, "x"))
    }

    fun `test a render in an abstract controller is not highlighted`() {
        val file = writeFile("$controllerDirectory/BaseController.php", """
            <?php
            namespace App\Controller;

            abstract class BaseController extends AppController
            {
                public function index() { ${'$'}this->render('missing'); }
            }
        """.trimIndent())
        assertEmpty(warned(file))
    }

    fun `test a render in a controller with subclasses is not highlighted`() {
        val base = controller("Base", body = "\$this->render('missing');")
        controller("Movie", parent = "BaseController")
        assertEmpty(warned(base))
    }

    fun `test a render after a template path that is not a constant is not highlighted`() {
        assertEmpty(warned(movieController("\$this->viewBuilder()->setTemplatePath(\$path);\n\$this->render('missing');")))
    }

    fun `test a render after a template path that is only partly a constant is not highlighted`() {
        assertEmpty(warned(movieController(
            "\$this->viewBuilder()->setTemplatePath(\$wide ? 'Shared' : \$path);\n\$this->render('missing');"
        )))
    }

    fun `test a render after a template path from a variable of constants is highlighted`() {
        assertEquals(listOf("'missing'"), warned(movieController(
            "\$path = 'Shared';\n\$this->viewBuilder()->setTemplatePath(\$path);\n\$this->render('missing');"
        )))
    }

    fun `test an interpolated name in a controller is not highlighted`() {
        assertEmpty(warned(movieController("\$this->render(\"report_\$type\");")))
    }

    fun `test a render in a controller setting its template path in initialize is not highlighted`() {
        val file = controller("Movie", members = """
            public function initialize(): void { ${'$'}this->viewBuilder()->setTemplatePath('Shared'); }
            public function index() { ${'$'}this->render('missing'); }
        """.trimIndent())
        assertEmpty(warned(file))
    }

    fun `test a render in a controller assigning viewPath in the action is not highlighted`() {
        assertEmpty(warned(movieController("\$this->viewPath = 'Shared';\n\$this->render('missing');")))
    }

    fun `test a render in a controller whose parent sets the theme is not highlighted`() {
        controller("Themed", members = "public function beforeRender(\\Cake\\Event\\EventInterface \$event) { \$this->viewBuilder()->setTheme('Dark'); }",
            parent = "AppController")
        assertEmpty(warned(controller("Movie", body = "\$this->render('missing');", parent = "ThemedController")))
    }

    fun `test a missing setTemplate in a cell is highlighted`() {
        val file = cell("Lamp", "public function display() { \$this->viewBuilder()->setTemplate('missing'); }")
        assertEquals(listOf("'missing'" to "View file 'Cell/Lamp/missing.ctp' not found"), warnings(file))
    }

    // The quick fix

    fun `test the fix with one place creates the file and opens it`() {
        applyFix(template("Movie/index", "echo \$this->element('side<caret>bar');"), "Create view file 'Element/sidebar.ctp'")
        assertEquals("<?php", textOf("cake3/src/Template/Element/sidebar.ctp"))
        assertEquals("sidebar.ctp", FileEditorManager.getInstance(project).selectedTextEditor!!.virtualFile.name)
    }

    fun `test the fix on an assigned name creates the file`() {
        applyFix(template("Movie/index", "\$name = 'side<caret>bar';\necho \$this->element(\$name);"),
            "Create view file 'Element/sidebar.ctp'")
        assertEquals("<?php", textOf("cake3/src/Template/Element/sidebar.ctp"))
    }

    fun `test the fix on a concatenated name creates the file`() {
        applyFix(template("Movie/index", "\$y = 'a';\necho \$this->element('x_<caret>' . \$y);"),
            "Create view file 'Element/x_a.ctp'")
        assertEquals("<?php", textOf("cake3/src/Template/Element/x_a.ctp"))
    }

    fun `test the fix on a concatenated name assigned to a variable creates the file`() {
        applyFix(template("Movie/index", "\$name = 'x_<caret>' . 'a';\necho \$this->element(\$name);"),
            "Create view file 'Element/x_a.ctp'")
        assertEquals("<?php", textOf("cake3/src/Template/Element/x_a.ctp"))
    }

    fun `test a literal a concatenated name is built from names no file of its own`() {
        val file = template("Movie/index", "\$y = 'a';\necho \$this->element('x_' . \$y);")
        configure(file)
        assertNull(MissingViewFile.of(literal(file, "a")))
        assertNull(MissingViewFile.of(literal(file, "x_")))
    }

    fun `test a literal that is a name and part of a concatenated name names its own file`() {
        val file = template("Movie/index", "\$y = 'a';\necho \$this->element(\$c ? \$y : 'x_' . \$y);")
        configure(file)
        assertEquals("Element/a.ctp", MissingViewFile.of(literal(file, "a"))!!.label)
    }

    fun `test the condition of a ternary names no file`() {
        val file = template("Movie/index", "echo \$this->element('c' ? 'a' : 'b');")
        configure(file)
        assertNull(MissingViewFile.of(literal(file, "c")))
        assertEquals("Element/a.ctp", MissingViewFile.of(literal(file, "a"))!!.label)
    }

    fun `test a name in the condition of a short ternary is highlighted`() {
        val file = template("Movie/index", "\$name = 'sidebar';\necho \$this->element(\$name ?: 'footer');")
        assertEquals(listOf("'sidebar'", "'footer'"), warned(file))
    }

    fun `test the fix on the condition of a short ternary creates the file`() {
        applyFix(template("Movie/index", "echo \$this->element('side<caret>bar' ?: 'footer');"),
            "Create view file 'Element/sidebar.ctp'")
        assertEquals("<?php", textOf("cake3/src/Template/Element/sidebar.ctp"))
    }

    fun `test the fix on a name assigned to the condition of a short ternary creates the file`() {
        applyFix(template("Movie/index", "\$name = 'side<caret>bar';\necho \$this->element(\$name ?: 'footer');"),
            "Create view file 'Element/sidebar.ctp'")
        assertEquals("<?php", textOf("cake3/src/Template/Element/sidebar.ctp"))
    }

    fun `test the fix in a controller creates the template where the marker would`() {
        applyFix(movieController("\$this->render('miss<caret>ing');"), "Create view file 'Movie/missing.ctp'")
        assertNotNull(textOf("cake3/src/Template/Movie/missing.ctp"))
    }

    fun `test the fix with several places offers each of the name's places`() {
        val file = movieController("\$this->viewBuilder()->setTemplatePath('Shared')->setTemplate('missing');")
        configure(file)
        val missing = MissingViewFile.of(literal(file, "missing"))!!
        assertEquals(
            listOf("src/Template/Shared/missing.ctp", "src/Template/Movie/missing.ctp"),
            missing.createActions().map { it.destinationPath.substringAfter("cake3/") }
        )
    }

    fun `test the fix with several places is offered on the fly`() {
        configure(movieController("\$this->viewBuilder()->setTemplatePath('Shared')->setTemplate('miss<caret>ing');"))
        assertNotNull(myFixture.findSingleIntention("Create view file 'Shared/missing.ctp'"))
    }

    fun `test a problem with several places has no fix in batch mode`() {
        val file = movieController("\$this->viewBuilder()->setTemplatePath('Shared')->setTemplate('missing');")
        val holder = ProblemsHolder(InspectionManager.getInstance(project), file, false)
        val visitor = MissingViewFileInspection().buildVisitor(holder, false)
        PsiTreeUtil.processElements(file) { it.accept(visitor); true }
        assertTrue(holder.results.single().fixes.isNullOrEmpty())
    }

    fun `test a problem with one place keeps its fix in batch mode`() {
        val file = movieController("\$this->render('missing');")
        val holder = ProblemsHolder(InspectionManager.getInstance(project), file, false)
        val visitor = MissingViewFileInspection().buildVisitor(holder, false)
        PsiTreeUtil.processElements(file) { it.accept(visitor); true }
        assertEquals(1, holder.results.single().fixes?.size)
    }

    fun `test an interpolated setTemplatePath after a known one is not highlighted`() {
        assertEmpty(warned(movieController("""
            ${'$'}this->viewBuilder()->setTemplatePath('Shared');
            ${'$'}this->viewBuilder()->setTemplatePath("x_${'$'}y");
            ${'$'}this->render('missing');
        """.trimIndent())))
    }
}
