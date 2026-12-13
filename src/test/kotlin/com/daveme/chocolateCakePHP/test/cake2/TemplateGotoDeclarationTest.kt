package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.view.TemplateGotoDeclarationHandler

class TemplateGotoDeclarationTest : Cake2BaseTestCase() {
    override fun setUpTestFiles() {
        configurePlugin(CakeTwoPluginConfig(pluginName = "Blog", pluginPath = "app/Plugin/Blog"))
        myFixture.configureByFiles(
            "cake2/app/Controller/AppController.php",
            "cake2/app/Controller/MovieController.php",
            "cake2/app/View/AppView.php",
            "cake2/app/View/Movie/artist.ctp",
            "cake2/app/View/Movie/film_director.ctp",
        )
    }

    fun `test TemplateGotoDeclarationHandler can go to render calls`() {
        configure(controller(
            action = "artist",
            body = "\$this->render('<caret>film_director');",
            parent = "\\Cake\\Controller\\Controller",
            namespace = "App\\Controller",
        ))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("film_director.ctp")
    }


    fun `test TemplateGotoDeclarationHandler does not go to render calls on other objects`() {
        configure(controller(action = "artist", body = """
            ${'$'}someOtherObject = new SomeOtherObject();
            ${'$'}someOtherObject->render('<caret>film_director');
        """.trimIndent(), parent = "\\Cake\\Controller\\Controller", namespace = "App\\Controller"))
        assertNoGotoTargets<TemplateGotoDeclarationHandler>()
    }

    fun `test TemplateGotoDeclarationHandler can go to view field assignment`() {
        configure(controller(
            action = "viewFieldTest",
            body = "\$this->view = '<caret>artist';",
            parent = "\\Cake\\Controller\\Controller",
            namespace = "App\\Controller",
        ))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("artist.ctp")
    }

    // Ternary / match expression tests (issue #280)

    fun `test goto declaration on ternary in render`() {
        configure(controller(
            action = "artist",
            body = "\$this->render(\$this->request->is('ajax') ? '<caret>film_director' : 'artist');",
        ))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("film_director.ctp")
    }

    fun `test goto declaration on true branch of ternary view field assignment`() {
        configure(controller(
            action = "viewFieldTest",
            body = "\$this->view = \$this->request->is('ajax') ? '<caret>artist' : 'film_director';",
        ))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("artist.ctp")
    }

    fun `test goto declaration on false branch of ternary view field assignment`() {
        configure(controller(
            action = "viewFieldTest",
            body = "\$this->view = \$this->request->is('ajax') ? 'artist' : '<caret>film_director';",
        ))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("film_director.ctp")
    }

    fun `test goto declaration on ternary condition in view field assignment does not navigate`() {
        configure(controller(
            action = "viewFieldTest",
            body = "\$this->view = \$this->kind === '<caret>artist' ? 'artist' : 'film_director';",
        ))
        assertNoGotoTargets<TemplateGotoDeclarationHandler>()
    }

    fun `test goto declaration on match arm in view field assignment`() {
        configure(controller(action = "viewFieldTest", body = """
            ${'$'}this->view = match (${'$'}this->request->param('kind')) {
                'one' => 'artist',
                default => '<caret>film_director',
            };
        """.trimIndent()))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("film_director.ctp")
    }

    // Local variable template tests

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
        assertEquals(listOf("app/View/Movie/film_director.ctp"), targetPaths())
    }

    fun `test render with a leading slash in an element goes to the template from the root`() {
        template("Admin/edit")
        configure(template("Elements/box", "echo \$this->render('<caret>/Admin/edit');"))
        assertEquals(listOf("app/View/Admin/edit.ctp"), targetPaths())
    }

    fun `test unslashed render in an element goes nowhere`() {
        configure(template("Elements/box", "echo \$this->render('<caret>artist');"))
        assertNoGotoTargets<TemplateGotoDeclarationHandler>()
    }

    fun `test render on a ternary branch in a template goes to that branch`() {
        configure(template("Movie/index", "echo \$this->render(\$a ? 'artist' : '<caret>film_director');"))
        assertEquals(listOf("app/View/Movie/film_director.ctp"), targetPaths())
    }

    fun `test prefixed render in a template goes to the plugin's and falls back to the app's`() {
        template("Movie/artist", directory = "cake2/app/Plugin/Blog/View")
        configure(template("Movie/index", "echo \$this->render('<caret>Blog.artist');"))
        assertEquals(
            listOf("app/Plugin/Blog/View/Movie/artist.ctp", "app/View/Movie/artist.ctp"),
            targetPaths()
        )
    }

    fun `test view field assignment with a wrong-case prefix that inflects to a plugin's name stays in the app`() {
        configurePlugin(CakeTwoPluginConfig(pluginName = "lower", pluginPath = "app/Plugin/lower"))
        template("Movie/film_director", directory = "cake2/app/Plugin/lower/View")
        template("Movie/lower.film_director")
        configure(controller(
            action = "viewFieldTest",
            body = "\$this->view = '<caret>Lower.filmDirector';",
            parent = "\\Cake\\Controller\\Controller",
            namespace = "App\\Controller",
        ))
        assertEquals(listOf("app/View/Movie/lower.film_director.ctp"), targetPaths())
    }

    private fun targetPaths(): List<String> =
        gotoTargets<TemplateGotoDeclarationHandler>().map { it.containingFile.virtualFile.path.substringAfter("/src/cake2/") }

    fun `test goto declaration on an interpolated render name gives no targets`() {
        configure(controller(action = "artist", body = "\$this->render(\"film<caret>_\$name\");"))
        assertNoGotoTargets<TemplateGotoDeclarationHandler>()
    }
}
