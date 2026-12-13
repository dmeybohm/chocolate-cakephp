package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.CakeThreePluginConfig
import com.daveme.chocolateCakePHP.view.TemplateGotoDeclarationHandler

class TemplateGotoDeclarationTest : Cake3BaseTestCase() {

    override val controllerParent = "\\Cake\\Controller\\Controller"

    override fun setUpTestFiles() {
        configurePlugin(CakeThreePluginConfig(pluginName = "Blog", namespace = "\\Blog", pluginPath = "plugins/Blog"))
        myFixture.configureByFiles(
            "cake3/src/Controller/AppController.php",
            "cake3/src/Controller/MovieController.php",
            "cake3/src/View/AppView.php",
            "cake3/src/Template/Movie/artist.ctp",
            "cake3/src/Template/Movie/film_director.ctp",
            "cake3/src/Template/Movie/Nested/custom.ctp",
            "cake3/src/Template/Movie/AnotherPath/different.ctp",
            "cake3/src/Template/Admin/edit.ctp",
            "cake3/src/Template/Reports/Monthly/summary.ctp",
            "cake3/src/Template/User/Profile/view.ctp",
        )
    }

    fun `test TemplateGotoDeclarationHandler can go to render calls`() {
        configure(controller(action = "artist", body = "\$this->render('<caret>film_director');"))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("film_director.ctp")
    }


    fun `test TemplateGotoDeclarationHandler does not go to render calls on other objects`() {
        configure(controller(action = "artist", body = """
            ${'$'}someOtherObject = new SomeOtherObject();
            ${'$'}someOtherObject->render('<caret>film_director');
        """.trimIndent()))
        assertNoGotoTargets<TemplateGotoDeclarationHandler>()
    }

    fun `test TemplateGotoDeclarationHandler can go to viewBuilder setTemplate calls`() {
        configure(controller(action = "viewBuilderTest", body = "\$this->viewBuilder()->setTemplate('<caret>artist');"))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("artist.ctp")
    }

    fun `test TemplateGotoDeclarationHandler can go to viewBuilder setTemplate with setTemplatePath`() {
        configure(controller(action = "viewBuilderWithPathTest", body = """
            ${'$'}this->viewBuilder()->setTemplatePath('Movie/Nested');
            ${'$'}this->viewBuilder()->setTemplate('<caret>custom');
        """.trimIndent()))

        assertGoesToFilename<TemplateGotoDeclarationHandler>("custom.ctp")
    }

    fun `test TemplateGotoDeclarationHandler handles multiple setTemplatePath calls`() {
        configure(controller(action = "multipleSetTemplatePathTest", body = """
            ${'$'}this->viewBuilder()->setTemplatePath('Movie/Nested');
            ${'$'}this->viewBuilder()->setTemplate('custom');

            // Change path - this should affect the next setTemplate
            ${'$'}this->viewBuilder()->setTemplatePath('Movie/AnotherPath');
            ${'$'}this->viewBuilder()->setTemplate('<caret>different');
        """.trimIndent()))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("different.ctp")
    }

    fun `test TemplateGotoDeclarationHandler with chained viewBuilder calls clicking on template`() {
        configure(controller(
            action = "chainedTest",
            body = "\$this->viewBuilder()->setTemplatePath('Movie/Nested')->setTemplate('<caret>custom');",
        ))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("custom.ctp")
    }

    fun `test TemplateGotoDeclarationHandler with chained viewBuilder calls clicking on path`() {
        configure(controller(
            action = "chainedTest",
            body = "\$this->viewBuilder()->setTemplatePath('<caret>Movie/Nested')->setTemplate('custom');",
        ))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("custom.ctp")
    }

    // Chain walking tests - structural vs offset-based

    fun `test viewBuilder chain with extra whitespace`() {
        configure(controller(
            action = "test",
            body = "\$this->viewBuilder()->setTemplatePath('Movie/Nested')  ->  setTemplate('<caret>custom');",
        ))
        val elements = gotoDeclarationHandlerTargets(TemplateGotoDeclarationHandler())
        // SHOULD resolve the chained path even with extra whitespace, but currently doesn't
        assertNotNull("Expected goto declaration to work with chained viewBuilder calls", elements)
        assertFalse("Expected to find navigation target for chained viewBuilder call", elements!!.isEmpty())
    }

    fun `test viewBuilder chain with comment between`() {
        configure(controller(
            action = "test",
            body = "\$this->viewBuilder()->setTemplatePath('Admin') /* some comment */ ->setTemplate('<caret>edit');",
        ))
        val elements = gotoDeclarationHandlerTargets(TemplateGotoDeclarationHandler())
        // SHOULD resolve the chained path even with comment between, but currently doesn't
        assertNotNull("Expected goto declaration to work with chained viewBuilder calls", elements)
        assertFalse("Expected to find navigation target for chained viewBuilder call", elements!!.isEmpty())
    }

    fun `test viewBuilder chain with newline`() {
        configure(controller(action = "test", body = """
            ${'$'}this->viewBuilder()
                ->setTemplatePath('Reports/Monthly')
                ->setTemplate('<caret>summary');
        """.trimIndent()))
        val elements = gotoDeclarationHandlerTargets(TemplateGotoDeclarationHandler())
        // SHOULD resolve the chained path even with newlines, but currently doesn't
        assertNotNull("Expected goto declaration to work with chained viewBuilder calls", elements)
        assertFalse("Expected to find navigation target for chained viewBuilder call", elements!!.isEmpty())
    }

    // Ternary / match expression tests (issue #280)

    fun `test goto declaration on ternary in render`() {
        configure(controller(
            action = "artist",
            body = "\$this->render(\$this->request->is('ajax') ? '<caret>film_director' : 'artist');",
        ))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("film_director.ctp")
    }

    fun `test goto declaration on ternary in setTemplate`() {
        configure(controller(
            action = "ternaryTest",
            body = "\$this->viewBuilder()->setTemplate(\$this->request->is('ajax') ? 'artist' : '<caret>film_director');",
        ))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("film_director.ctp")
    }

    fun `test goto declaration on match arm in setTemplate`() {
        configure(controller(action = "matchTest", body = """
            ${'$'}this->viewBuilder()->setTemplate(match (${'$'}this->request->getParam('kind')) {
                'one' => '<caret>artist',
                default => 'film_director',
            });
        """.trimIndent()))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("artist.ctp")
    }

    fun `test goto declaration on ternary template in chained viewBuilder call`() {
        configure(controller(
            action = "chainedTest",
            body = "\$this->viewBuilder()->setTemplatePath('Movie/Nested')->setTemplate(\$x ? 'missing' : '<caret>custom');",
        ))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("custom.ctp")
    }

    // Local variable template tests

    fun `test goto declaration on setTemplate after a variable setTemplatePath`() {
        configure(controller(action = "pathTest", body = """
            ${'$'}path = 'Movie/Nested';
            ${'$'}this->viewBuilder()->setTemplatePath(${'$'}path);
            ${'$'}this->viewBuilder()->setTemplate('<caret>custom');
        """.trimIndent()))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("custom.ctp")
    }

    fun `test goto declaration on the variable itself yields no targets from the template handler`() {
        configure(controller(action = "artist", body = """
            ${'$'}template = 'film_director';
            ${'$'}this->render(${'$'}temp<caret>late);
        """.trimIndent()))
        // PhpStorm's own navigation to the variable's assignment must win
        assertNoGotoTargets<TemplateGotoDeclarationHandler>()
    }

    fun `test render in a template goes to the template in its directory`() {
        configure(template("Movie/index", "echo \$this->render('<caret>filmDirector');"))
        assertEquals(listOf("src/Template/Movie/film_director.ctp"), targetPaths())
    }

    fun `test render with a leading slash in an element goes to the template from the root`() {
        template("Admin/edit")
        configure(template("Element/box", "echo \$this->render('<caret>/Admin/edit');"))
        assertEquals(listOf("src/Template/Admin/edit.ctp"), targetPaths())
    }

    fun `test unslashed render in an element goes nowhere`() {
        configure(template("Element/box", "echo \$this->render('<caret>artist');"))
        assertNoGotoTargets<TemplateGotoDeclarationHandler>()
    }

    fun `test render on a ternary branch in a template goes to that branch`() {
        configure(template("Movie/index", "echo \$this->render(\$a ? 'artist' : '<caret>film_director');"))
        assertEquals(listOf("src/Template/Movie/film_director.ctp"), targetPaths())
    }

    fun `test prefixed render in a template goes to the plugin's and falls back to the app's`() {
        template("Movie/artist", directory = "cake3/plugins/Blog/src/Template")
        configure(template("Movie/index", "echo \$this->render('<caret>Blog.artist');"))
        assertEquals(
            listOf("plugins/Blog/src/Template/Movie/artist.ctp", "src/Template/Movie/artist.ctp"),
            targetPaths()
        )
    }

    private fun targetPaths(): List<String> =
        gotoTargets<TemplateGotoDeclarationHandler>().map { it.containingFile.virtualFile.path.substringAfter("/src/cake3/") }

    fun `test goto declaration on an interpolated render name gives no targets`() {
        configure(controller(action = "artist", body = "\$this->render(\"film<caret>_\$name\");"))
        assertNoGotoTargets<TemplateGotoDeclarationHandler>()
    }
}
