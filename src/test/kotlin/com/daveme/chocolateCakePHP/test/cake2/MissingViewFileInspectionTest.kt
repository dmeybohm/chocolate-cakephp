package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.core.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.view.template.MissingViewFile
import com.daveme.chocolateCakePHP.view.template.MissingViewFileInspection
import com.intellij.codeInspection.InspectionManager
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil

class MissingViewFileInspectionTest : Cake2BaseTestCase() {

    private val blog = "cake2/app/Plugin/Blog/View"

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake2/app/Controller/AppController.php")
        // A controller's templates are looked for only in a templates directory that exists:
        writeFile("$templatesDirectory/.keep", "")
        myFixture.enableInspections(MissingViewFileInspection())
    }

    private fun warnings(file: PsiFile) = highlights(file, HighlightSeverity.WEAK_WARNING, "View file")

    private fun warned(file: PsiFile): List<String> = warnings(file).map { it.first }

    private fun movieController(body: String) = controller("Movie", body = body, namespace = null)

    private fun configureBlog() =
        configurePlugin(CakeTwoPluginConfig(pluginName = "Blog", pluginPath = "app/Plugin/Blog"))

    // View files

    fun `test a missing element is highlighted`() {
        assertEquals(
            listOf("'sidebar'" to "View file 'Elements/sidebar.ctp' not found"),
            warnings(template("Movie/index", "echo \$this->element('sidebar');"))
        )
    }

    fun `test an existing element is not highlighted`() {
        template("Elements/sidebar")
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
        template("Elements/sidebar")
        val file = template("Movie/index", "echo \$this->element(\$wide ? 'sidebar' : 'footer');")
        assertEquals(listOf("'footer'"), warned(file))
    }

    fun `test a name assigned to a variable is highlighted in the assignment`() {
        val file = template("Movie/index", "\$name = 'sidebar';\necho \$this->element(\$name);")
        assertEquals(listOf("'sidebar'" to "View file 'Elements/sidebar.ctp' not found"), warnings(file))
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
                "'missing'" to "View file 'Elements/missing.ctp' not found",
                "'missing'" to "View file 'Movie/missing.ctp' not found",
            ),
            warnings.toSet()
        )
    }

    fun `test the fix for the second file a shared name names creates that file`() {
        applyFix(template("Movie/index", "\$name = 'miss<caret>ing';\necho \$this->element(\$name);\necho \$this->render(\$name);"),
            "Create view file 'Movie/missing.ctp'")
        assertNotNull(textOf("cake2/app/View/Movie/missing.ctp"))
        assertNull(textOf("cake2/app/View/Elements/missing.ctp"))
    }

    fun `test a parameter is not highlighted`() {
        assertEmpty(warned(controller("Movie", namespace = null, members = "public function index(\$name = 'missing') { \$this->render(\$name); }")))
    }

    fun `test a name assigned to a variable in a controller is highlighted`() {
        assertEquals(listOf("'missing'"), warned(movieController("\$view = 'missing';\n\$this->render(\$view);")))
    }

    fun `test a concatenated name is not highlighted`() {
        assertEmpty(warned(template("Movie/index", "echo \$this->element(\$dir . 'sidebar');")))
    }

    fun `test an element with ignoreMissing is not highlighted`() {
        assertEmpty(warned(template("Movie/index", "echo \$this->element('sidebar', array(), array('ignoreMissing' => true));")))
    }

    fun `test an element with ignoreMissing false is highlighted`() {
        assertEquals(
            listOf("'sidebar'"),
            warned(template("Movie/index", "echo \$this->element('sidebar', array(), array('ignoreMissing' => false));"))
        )
    }

    fun `test an element with the plugin option is not highlighted`() {
        assertEmpty(warned(template("Movie/index", "echo \$this->element('sidebar', array(), array('plugin' => 'Blog'));")))
    }

    fun `test an element with an option key that is not a literal is not highlighted`() {
        assertEmpty(warned(template("Movie/index", "echo \$this->element('sidebar', array(), array(\$key => true));")))
    }

    fun `test an interpolated name is not highlighted`() {
        assertEmpty(warned(template("Movie/index", "echo \$this->element(\"cards/\$type\");")))
    }

    fun `test an element with options that are not an array literal is not highlighted`() {
        assertEmpty(warned(template("Movie/index", "echo \$this->element('sidebar', array(), \$options);")))
    }

    fun `test a dotted prefix naming no configured plugin is not highlighted`() {
        assertEmpty(warned(template("Movie/index", "echo \$this->element('DebugKit.toolbar');")))
    }

    fun `test a missing element of a configured plugin is highlighted`() {
        configureBlog()
        writeFile("$blog/Elements/.keep", "")
        assertEquals(listOf("'Blog.sidebar'"), warned(template("Movie/index", "echo \$this->element('Blog.sidebar');")))
    }

    fun `test an element only a theme has is not highlighted`() {
        template("Elements/sidebar", directory = "cake2/app/View/Themed/Dark")
        assertEmpty(warned(template("Movie/index", "echo \$this->element('sidebar');")))
    }

    fun `test an element in the framework's templates is not highlighted`() {
        assertEmpty(warned(template("Layouts/default", "echo \$this->element('sql_dump');")))
    }

    fun `test a relative render in an element is not highlighted`() {
        assertEmpty(warned(template("Elements/sidebar", "echo \$this->render('other');")))
    }

    fun `test an element only in a data view subdirectory is highlighted`() {
        template("Elements/json/box")
        assertEquals(listOf("'box'"), warned(template("Movie/index", "echo \$this->element('box');")))
    }

    fun `test a render in a data view template finds the template beside it`() {
        template("Movie/json/export")
        assertEmpty(warned(template("Movie/json/index", "echo \$this->render('export');")))
    }

    // Controllers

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

    fun `test a missing view property is highlighted`() {
        assertEquals(
            listOf("'missing'" to "View file 'Movie/missing.ctp' not found"),
            warnings(movieController("\$this->view = 'missing';"))
        )
    }

    fun `test an existing view property is not highlighted`() {
        template("Movie/other")
        assertEmpty(warned(movieController("\$this->view = 'other';")))
    }

    fun `test an interpolated name in a controller is not highlighted`() {
        assertEmpty(warned(movieController("\$this->render(\"report_\$type\");")))
    }

    fun `test a render of a template only a data view has is not highlighted`() {
        template("Movie/json/export")
        assertEmpty(warned(movieController("\$this->render('export');")))
    }

    fun `test a render in an abstract controller is not highlighted`() {
        assertEmpty(warned(writeFile("$controllerDirectory/BaseController.php", """
            <?php
            abstract class BaseController extends AppController
            {
                public function index() { ${'$'}this->render('missing'); }
            }
        """.trimIndent())))
    }

    fun `test a render of a template only the theme a parent controller sets has is not highlighted`() {
        controller("Themed", members = "public \$theme = 'Dark';")
        template("Movie/other", directory = "$templatesDirectory/Themed/Dark")
        assertEmpty(warned(controller("Movie", body = "\$this->render('other');", parent = "ThemedController")))
        assertEquals(
            listOf("'missing'"),
            warned(controller("Movie", body = "\$this->render('missing');", parent = "ThemedController"))
        )
    }

    fun `test a render in a controller with subclasses is not highlighted`() {
        val base = controller("Base", body = "\$this->render('missing');", namespace = null)
        controller("Movie", parent = "BaseController", namespace = null)
        assertEmpty(warned(base))
    }

    fun `test a missing template under a view path set in the action is highlighted`() {
        for (naming in listOf("\$this->view = 'missing';", "\$this->render('missing');")) {
            assertEquals(
                listOf("'missing'" to "View file 'Shared/missing.ctp' not found"),
                warnings(movieController("\$this->viewPath = 'Shared';\n$naming"))
            )
        }
    }

    fun `test an existing template under a view path set in the action is not highlighted`() {
        template("Shared/other")
        assertEmpty(warned(movieController("\$this->viewPath = 'Shared';\n\$this->view = 'other';")))
    }

    fun `test a template name after a view path that is not known is not highlighted`() {
        for (path in listOf("= \$this->directory();", "= \$this->isAdmin() ? 'Admin' : \$this->directory();", ".= '/Sub';")) {
            assertEmpty(warned(movieController("\$this->viewPath $path\n\$this->view = 'missing';")))
        }
    }

    fun `test a render in a controller setting its view path in another method is not highlighted`() {
        val file = controller("Movie", namespace = null, members = """
            private function share() { ${'$'}this->viewPath = 'Shared'; }
            public function index() { ${'$'}this->share(); ${'$'}this->viewPath = 'Other'; ${'$'}this->render('missing'); }
        """.trimIndent())
        assertEmpty(warned(file))
    }

    fun `test a render in a controller setting its view path in beforeFilter is not highlighted`() {
        val file = controller("Movie", namespace = null, members = """
            public function beforeFilter() { ${'$'}this->viewPath = 'Shared'; }
            public function index() { ${'$'}this->render('missing'); }
        """.trimIndent())
        assertEmpty(warned(file))
    }

    fun `test a render in a controller declaring its view path is not highlighted`() {
        val file = controller("Movie", namespace = null, members = """
            public ${'$'}viewPath = 'Shared';
            public function index() { ${'$'}this->render('missing'); }
        """.trimIndent())
        assertEmpty(warned(file))
    }

    // The quick fix

    fun `test the fix with one place creates the file and opens it`() {
        applyFix(template("Movie/index", "echo \$this->element('side<caret>bar');"), "Create view file 'Elements/sidebar.ctp'")
        assertEquals("<?php", textOf("cake2/app/View/Elements/sidebar.ctp"))
        assertEquals("sidebar.ctp", FileEditorManager.getInstance(project).selectedTextEditor!!.virtualFile.name)
    }

    fun `test the fix on an assigned name creates the file`() {
        applyFix(template("Movie/index", "\$name = 'side<caret>bar';\necho \$this->element(\$name);"),
            "Create view file 'Elements/sidebar.ctp'")
        assertEquals("<?php", textOf("cake2/app/View/Elements/sidebar.ctp"))
    }

    fun `test the fix on a concatenated name creates the file`() {
        applyFix(template("Movie/index", "\$y = 'a';\necho \$this->element('x_<caret>' . \$y);"),
            "Create view file 'Elements/x_a.ctp'")
        assertEquals("<?php", textOf("cake2/app/View/Elements/x_a.ctp"))
    }

    fun `test the fix on a concatenated name assigned to a variable creates the file`() {
        applyFix(template("Movie/index", "\$name = 'x_<caret>' . 'a';\necho \$this->element(\$name);"),
            "Create view file 'Elements/x_a.ctp'")
        assertEquals("<?php", textOf("cake2/app/View/Elements/x_a.ctp"))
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
        assertEquals("Elements/a.ctp", MissingViewFile.of(literal(file, "a"))!!.label)
    }

    fun `test the condition of a ternary names no file`() {
        val file = template("Movie/index", "echo \$this->element('c' ? 'a' : 'b');")
        configure(file)
        assertNull(MissingViewFile.of(literal(file, "c")))
        assertEquals("Elements/a.ctp", MissingViewFile.of(literal(file, "a"))!!.label)
    }

    fun `test a name in the condition of a short ternary is highlighted`() {
        val file = template("Movie/index", "\$name = 'sidebar';\necho \$this->element(\$name ?: 'footer');")
        assertEquals(listOf("'sidebar'", "'footer'"), warned(file))
    }

    fun `test the fix on the condition of a short ternary creates the file`() {
        applyFix(template("Movie/index", "echo \$this->element('side<caret>bar' ?: 'footer');"),
            "Create view file 'Elements/sidebar.ctp'")
        assertEquals("<?php", textOf("cake2/app/View/Elements/sidebar.ctp"))
    }

    fun `test the fix on a name assigned to the condition of a short ternary creates the file`() {
        applyFix(template("Movie/index", "\$name = 'side<caret>bar';\necho \$this->element(\$name ?: 'footer');"),
            "Create view file 'Elements/sidebar.ctp'")
        assertEquals("<?php", textOf("cake2/app/View/Elements/sidebar.ctp"))
    }

    fun `test the fix for a view property creates the template`() {
        applyFix(movieController("\$this->view = 'miss<caret>ing';"), "Create view file 'Movie/missing.ctp'")
        assertNotNull(textOf("cake2/app/View/Movie/missing.ctp"))
    }

    fun `test the fix with several places offers each of the name's places`() {
        configureBlog()
        controller("Articles", members = "public function index() {}", namespace = null,
            directory = "cake2/app/Plugin/Blog/Controller")
        val file = template("Articles/index", "echo \$this->element('sidebar');", directory = blog)
        configure(file)
        val missing = MissingViewFile.of(literal(file, "sidebar"))!!
        assertEquals(
            listOf("app/Plugin/Blog/View/Elements/sidebar.ctp", "app/View/Elements/sidebar.ctp"),
            missing.createActions().map { it.destinationPath.substringAfter("cake2/") }
        )
    }

    fun `test a problem with one place keeps its fix in batch mode`() {
        val file = movieController("\$this->render('missing');")
        val holder = ProblemsHolder(InspectionManager.getInstance(project), file, false)
        val visitor = MissingViewFileInspection().buildVisitor(holder, false)
        PsiTreeUtil.processElements(file) { it.accept(visitor); true }
        assertEquals(1, holder.results.single().fixes?.size)
    }
}
