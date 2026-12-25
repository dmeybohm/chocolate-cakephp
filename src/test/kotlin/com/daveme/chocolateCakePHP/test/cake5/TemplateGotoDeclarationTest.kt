package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.view.TemplateGotoDeclarationHandler

class TemplateGotoDeclarationTest : Cake5BaseTestCase() {

    override val controllerParent = "\\Cake\\Controller\\Controller"

    override fun setUpTestFiles() {
        configurePlugin(CakeThreeAndLaterPluginConfig(pluginName = "Blog", namespace = "\\Blog", pluginPath = "plugins/Blog"))
        myFixture.configureByFiles(
            "cake5/src5/Controller/AppController.php",
            "cake5/src5/Controller/MovieController.php",
            "cake5/src5/View/AppView.php",
            "cake5/templates/Movie/artist.php",
            "cake5/templates/Movie/film_director.php",
            "cake5/templates/Movie/Nested/custom.php",
            "cake5/templates/Movie/AnotherPath/different.php",
            "cake5/templates/Admin/edit.php",
            "cake5/templates/Reports/Monthly/summary.php",
            "cake5/templates/User/Profile/view.php",
        )
    }

    fun `test TemplateGotoDeclarationHandler can go to render calls`() {
        configure(controller(action = "artist", body = "\$this->render('<caret>film_director');"))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("film_director.php")
    }

    fun `test TemplateGotoDeclarationHandler ignores the case of the method`() {
        configure(controller(action = "artist", body = "\$this->Render('<caret>film_director');"))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("film_director.php")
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
        assertGoesToFilename<TemplateGotoDeclarationHandler>("artist.php")
    }

    fun `test TemplateGotoDeclarationHandler can go to viewBuilder setTemplate with setTemplatePath`() {
        configure(controller(action = "viewBuilderWithPathTest", body = """
            ${'$'}this->viewBuilder()->setTemplatePath('Movie/Nested');
            ${'$'}this->viewBuilder()->setTemplate('<caret>custom');
        """.trimIndent()))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("custom.php")
    }

    fun `test TemplateGotoDeclarationHandler handles multiple setTemplatePath calls`() {
        configure(controller(action = "multipleSetTemplatePathTest", body = """
            ${'$'}this->viewBuilder()->setTemplatePath('Movie/Nested');
            ${'$'}this->viewBuilder()->setTemplate('custom');

            // Change path - this should affect the next setTemplate
            ${'$'}this->viewBuilder()->setTemplatePath('Movie/AnotherPath');
            ${'$'}this->viewBuilder()->setTemplate('<caret>different');
        """.trimIndent()))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("different.php")
    }

    fun `test TemplateGotoDeclarationHandler with chained viewBuilder calls clicking on template`() {
        configure(controller(
            action = "chainedTest",
            body = "\$this->viewBuilder()->setTemplatePath('Movie/Nested')->setTemplate('<caret>custom');",
        ))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("custom.php")
    }

    fun `test TemplateGotoDeclarationHandler with chained viewBuilder calls clicking on path`() {
        configure(controller(
            action = "chainedTest",
            body = "\$this->viewBuilder()->setTemplatePath('<caret>Movie/Nested')->setTemplate('custom');",
        ))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("custom.php")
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

    fun `test viewBuilder chain with multiple formatting variations`() {
        configure(controller(action = "test", body = """
            ${'$'}this->viewBuilder()
                ->  setTemplatePath(  'User/Profile'  )
                    ->
                setTemplate(  '<caret>view'  );
        """.trimIndent()))
        val elements = gotoDeclarationHandlerTargets(TemplateGotoDeclarationHandler())
        // SHOULD resolve the chained path even with complex formatting, but currently doesn't
        assertNotNull("Expected goto declaration to work with chained viewBuilder calls", elements)
        assertFalse("Expected to find navigation target for chained viewBuilder call", elements!!.isEmpty())
    }

    // Path normalization tests

    fun `test viewBuilder path with double slashes is normalized`() {
        configure(controller(
            action = "test",
            body = "\$this->viewBuilder()->setTemplatePath('Movie//Nested')->setTemplate('<caret>custom');",
        ))
        val elements = gotoDeclarationHandlerTargets(TemplateGotoDeclarationHandler())
        // SHOULD normalize double slashes in path, but currently doesn't
        assertNotNull("Expected goto declaration to normalize path with double slashes", elements)
        assertFalse("Expected to find navigation target with normalized path", elements!!.isEmpty())
    }

    fun `test viewBuilder path with whitespace is normalized`() {
        configure(controller(
            action = "test",
            body = "\$this->viewBuilder()->setTemplatePath(' Movie/Nested ')->setTemplate('<caret>custom');",
        ))
        val elements = gotoDeclarationHandlerTargets(TemplateGotoDeclarationHandler())
        // SHOULD normalize whitespace in path, but currently doesn't
        assertNotNull("Expected goto declaration to normalize path with whitespace", elements)
        assertFalse("Expected to find navigation target with normalized path", elements!!.isEmpty())
    }

    // Ternary / match expression tests (issue #280)

    fun `test goto declaration on true branch of ternary in render`() {
        configure(controller(
            action = "artist",
            body = "\$this->render(\$this->request->is('ajax') ? '<caret>film_director' : 'artist');",
        ))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("film_director.php")
    }

    fun `test goto declaration on false branch of ternary in render`() {
        configure(controller(
            action = "artist",
            body = "\$this->render(\$this->request->is('ajax') ? 'film_director' : '<caret>artist');",
        ))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("artist.php")
    }

    fun `test goto declaration on ternary condition literal does not navigate`() {
        configure(controller(
            action = "artist",
            body = "\$this->render(\$this->kind === '<caret>artist' ? 'film_director' : 'artist');",
        ))
        assertNoGotoTargets<TemplateGotoDeclarationHandler>()
    }

    fun `test goto declaration on the condition of a short ternary in render`() {
        configure(controller(
            action = "artist",
            body = "\$this->render('<caret>film_director' ?: 'artist');",
        ))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("film_director.php")
    }

    fun `test goto declaration on ternary in setTemplate`() {
        configure(controller(
            action = "ternaryTest",
            body = "\$this->viewBuilder()->setTemplate(\$this->request->is('ajax') ? 'artist' : '<caret>film_director');",
        ))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("film_director.php")
    }

    fun `test goto declaration on short ternary in setTemplate`() {
        configure(controller(
            action = "ternaryTest",
            body = "\$this->viewBuilder()->setTemplate(\$this->template ?: '<caret>artist');",
        ))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("artist.php")
    }

    fun `test goto declaration on nested parenthesized ternary in setTemplate`() {
        configure(controller(
            action = "ternaryTest",
            body = "\$this->viewBuilder()->setTemplate(\$a ? 'artist' : (\$b ? '<caret>film_director' : 'artist'));",
        ))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("film_director.php")
    }

    fun `test goto declaration on match arm in setTemplate`() {
        configure(controller(action = "matchTest", body = """
            ${'$'}this->viewBuilder()->setTemplate(match (${'$'}this->request->getParam('kind')) {
                'one' => 'artist',
                default => '<caret>film_director',
            });
        """.trimIndent()))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("film_director.php")
    }

    fun `test goto declaration on non-default match arm in setTemplate`() {
        configure(controller(action = "matchTest", body = """
            ${'$'}this->viewBuilder()->setTemplate(match (${'$'}this->request->getParam('kind')) {
                'one', 'two' => '<caret>artist',
                default => 'film_director',
            });
        """.trimIndent()))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("artist.php")
    }

    fun `test goto declaration on match arm condition does not navigate`() {
        configure(controller(action = "matchTest", body = """
            ${'$'}this->viewBuilder()->setTemplate(match (${'$'}this->request->getParam('kind')) {
                '<caret>artist' => 'film_director',
                default => 'artist',
            });
        """.trimIndent()))
        assertNoGotoTargets<TemplateGotoDeclarationHandler>()
    }

    fun `test goto declaration on ternary template in chained viewBuilder call`() {
        configure(controller(
            action = "chainedTest",
            body = "\$this->viewBuilder()->setTemplatePath('Movie/Nested')->setTemplate(\$x ? 'missing' : '<caret>custom');",
        ))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("custom.php")
    }

    fun `test goto declaration on path of chained viewBuilder call with ternary template`() {
        configure(controller(
            action = "chainedTest",
            body = "\$this->viewBuilder()->setTemplatePath('<caret>Movie/Nested')->setTemplate(\$x ? 'missing' : 'custom');",
        ))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("custom.php")
    }

    fun `test goto declaration on setTemplate after ternary setTemplatePath`() {
        configure(controller(action = "pathTest", body = """
            ${'$'}this->viewBuilder()->setTemplatePath(${'$'}x ? 'Movie/AnotherPath' : 'Movie/Nested');
            ${'$'}this->viewBuilder()->setTemplate('<caret>custom');
        """.trimIndent()))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("custom.php")
    }

    // Local variable template tests

    fun `test goto declaration on setTemplate after a variable setTemplatePath`() {
        configure(controller(action = "pathTest", body = """
            ${'$'}path = 'Movie/Nested';
            ${'$'}this->viewBuilder()->setTemplatePath(${'$'}path);
            ${'$'}this->viewBuilder()->setTemplate('<caret>custom');
        """.trimIndent()))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("custom.php")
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
        assertEquals(listOf("templates/Movie/film_director.php"), gotoPaths<TemplateGotoDeclarationHandler>())
    }

    fun `test render with a leading slash in an element goes to the template from the root`() {
        template("Admin/edit")
        configure(template("element/box", "echo \$this->render('<caret>/Admin/edit');"))
        assertEquals(listOf("templates/Admin/edit.php"), gotoPaths<TemplateGotoDeclarationHandler>())
    }

    fun `test unslashed render in an element goes nowhere`() {
        configure(template("element/box", "echo \$this->render('<caret>artist');"))
        assertNoGotoTargets<TemplateGotoDeclarationHandler>()
    }

    fun `test render on a ternary branch in a template goes to that branch`() {
        configure(template("Movie/index", "echo \$this->render(\$a ? 'artist' : '<caret>film_director');"))
        assertEquals(listOf("templates/Movie/film_director.php"), gotoPaths<TemplateGotoDeclarationHandler>())
    }

    fun `test prefixed render in a template goes to the plugin's and falls back to the app's`() {
        template("Movie/artist", directory = "cake5/plugins/Blog/templates")
        configure(template("Movie/index", "echo \$this->render('<caret>Blog.artist');"))
        assertEquals(
            listOf("plugins/Blog/templates/Movie/artist.php", "templates/Movie/artist.php"),
            gotoPaths<TemplateGotoDeclarationHandler>()
        )
    }

    fun `test render with an unknown plugin prefix in a template goes to the app's template named in full`() {
        template("Movie/artist", directory = "cake5/plugins/UnknownPlugin/templates")
        template("Movie/unknown_plugin.artist")
        configure(template("Movie/index", "echo \$this->render('<caret>UnknownPlugin.artist');"))
        assertEquals(listOf("templates/Movie/unknown_plugin.artist.php"), gotoPaths<TemplateGotoDeclarationHandler>())
    }

    fun `test render in a controller with an unknown plugin prefix goes to the template named in full`() {
        template("Movie/unknown_plugin.film_director")
        configure(controller(action = "artist", body = "\$this->render('<caret>UnknownPlugin.filmDirector');"))
        assertEquals(listOf("templates/Movie/unknown_plugin.film_director.php"), gotoPaths<TemplateGotoDeclarationHandler>())
    }

    fun `test setTemplate with an unknown plugin prefix is under the template path`() {
        template("Movie/Nested/unknown_plugin.custom")
        configure(controller(action = "artist", body = """
            ${'$'}this->viewBuilder()->setTemplatePath('Movie/Nested');
            ${'$'}this->viewBuilder()->setTemplate('<caret>UnknownPlugin.custom');
        """.trimIndent()))
        assertEquals(listOf("templates/Movie/Nested/unknown_plugin.custom.php"), gotoPaths<TemplateGotoDeclarationHandler>())
    }

    fun `test render in a controller with a wrong-case prefix that inflects to a plugin's name stays in the app`() {
        configurePlugin(CakeThreeAndLaterPluginConfig(pluginName = "lower", namespace = "\\Lower", pluginPath = "plugins/lower"))
        template("Movie/film_director", directory = "cake5/plugins/lower/templates")
        template("Movie/lower.film_director")
        configure(controller(action = "artist", body = "\$this->render('<caret>Lower.filmDirector');"))
        assertEquals(listOf("templates/Movie/lower.film_director.php"), gotoPaths<TemplateGotoDeclarationHandler>())
    }

    fun `test setTemplate with a wrong-case prefix that inflects to a plugin's name is under the template path`() {
        configurePlugin(CakeThreeAndLaterPluginConfig(pluginName = "lower", namespace = "\\Lower", pluginPath = "plugins/lower"))
        template("Movie/Nested/lower.custom")
        configure(controller(action = "artist", body = """
            ${'$'}this->viewBuilder()->setTemplatePath('Movie/Nested');
            ${'$'}this->viewBuilder()->setTemplate('<caret>Lower.custom');
        """.trimIndent()))
        assertEquals(listOf("templates/Movie/Nested/lower.custom.php"), gotoPaths<TemplateGotoDeclarationHandler>())
    }

    fun `test goto declaration on an interpolated render name gives no targets`() {
        configure(controller(action = "artist", body = "\$this->render(\"film<caret>_\$name\");"))
        assertNoGotoTargets<TemplateGotoDeclarationHandler>()
    }
}
