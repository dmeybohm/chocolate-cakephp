package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.view.ElementGotoDeclarationHandler

class ElementGotoDeclarationTest : Cake5BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake5/src5/Controller/AppController.php",
            "cake5/src5/Controller/MovieController.php",
            "cake5/src5/View/AppView.php",
            "cake5/templates/Movie/artist.php",
            "cake5/templates/Movie/film_director.php",
            "cake5/templates/element/Director/filmography.php",
            "cake5/templates/element/breadcrumb.php",
        )
    }

    fun `test ElementGotoDeclarationHandler can go to render calls`() {
        configure(template("Movie/artist", "\$this->element('<caret>Director/filmography');"))
        assertGoesToFilename<ElementGotoDeclarationHandler>("filmography.php")
    }

    fun `test ElementGotoDeclarationHandler does not go to render calls on other objects`() {
        configure(template("Movie/artist", """
        ${'$'}obj = new SomeOtherObject();
        ${'$'}obj->element('<caret>Director/filmography');
        """.trimIndent()))
        assertNoGotoTargets<ElementGotoDeclarationHandler>()
    }

    fun `test goto declaration on true branch of ternary in element`() {
        configure(template("Movie/artist", "echo \$this->element(\$compact ? '<caret>Director/filmography' : 'breadcrumb');"))
        assertGoesToFilename<ElementGotoDeclarationHandler>("filmography.php")
    }

    fun `test goto declaration on false branch of ternary in element`() {
        configure(template("Movie/artist", "echo \$this->element(\$compact ? 'Director/filmography' : '<caret>breadcrumb');"))
        assertGoesToFilename<ElementGotoDeclarationHandler>("breadcrumb.php")
    }

    fun `test goto declaration on match arm in element`() {
        configure(template("Movie/artist", """
        echo ${'$'}this->element(match (${'$'}mode) {
            'full' => '<caret>Director/filmography',
            default => 'breadcrumb',
        });
        """.trimIndent()))
        assertGoesToFilename<ElementGotoDeclarationHandler>("filmography.php")
    }

    fun `test goto declaration on ternary condition literal in element does not navigate`() {
        configure(template("Movie/artist", "echo \$this->element((\$mode === 'Director/<caret>filmography') ? 'breadcrumb' : 'breadcrumb');"))
        assertNoGotoTargets<ElementGotoDeclarationHandler>()
    }

    fun `test unprefixed element in an app template does not reach an unrelated plugin's element`() {
        writeFile("cake5/vendor/test/test_plugin/templates/element/sidebar.php", "<?php\necho 1;\n")
        configure(template("Movie/artist", "echo \$this->element('<caret>sidebar');"))
        assertNoGotoTargets<ElementGotoDeclarationHandler>()
    }

    // A plugin has its own source directory, named like the app's, so the app's
    // templates are not above the plugin's view files:
    fun `test unprefixed element in a plugin template reaches the app's element`() {
        template("element/breadcrumb")
        controller("Articles", members = "public function index() {}", namespace = "Blog\\Controller",
            directory = "cake5/plugins/Blog/src5/Controller")
        configure(template("Articles/index", "echo \$this->element('<caret>breadcrumb');",
            directory = "cake5/plugins/Blog/templates"))
        assertEquals(listOf("templates/element/breadcrumb.php"), targetPaths())
    }

    fun `test unprefixed element in a plugin template reaches the plugin's element and the app's`() {
        template("element/breadcrumb")
        controller("Articles", members = "public function index() {}", namespace = "Blog\\Controller",
            directory = "cake5/plugins/Blog/src5/Controller")
        template("element/breadcrumb", directory = "cake5/plugins/Blog/templates")
        configure(template("Articles/index", "echo \$this->element('<caret>breadcrumb');",
            directory = "cake5/plugins/Blog/templates"))
        assertEquals(
            listOf("plugins/Blog/templates/element/breadcrumb.php", "templates/element/breadcrumb.php"),
            targetPaths()
        )
    }

    fun `test unprefixed element in an app template a plugin controller falls back to reaches the plugin's`() {
        controller("Movie", members = "public function artist() {}", namespace = "Blog\\Controller",
            directory = "cake5/plugins/Blog/src5/Controller")
        template("element/sidebar", directory = "cake5/plugins/Blog/templates")
        configure(template("Movie/artist", "echo \$this->element('<caret>sidebar');"))
        assertEquals(listOf("plugins/Blog/templates/element/sidebar.php"), targetPaths())
    }

    fun `test prefixed element reaches the plugin's and falls back to the app's`() {
        template("element/breadcrumb")
        template("element/breadcrumb", directory = "cake5/vendor/test/test_plugin/templates")
        configure(template("Movie/artist", "echo \$this->element('<caret>TestPlugin.breadcrumb');"))
        assertEquals(
            listOf("vendor/test/test_plugin/templates/element/breadcrumb.php", "templates/element/breadcrumb.php"),
            targetPaths()
        )
    }

    fun `test the app's override directory for a plugin is a target`() {
        template("element/breadcrumb")
        template("element/breadcrumb", directory = "cake5/templates/plugin/TestPlugin")
        configure(template("Movie/artist", "echo \$this->element('<caret>TestPlugin.breadcrumb');"))
        assertEquals(
            listOf("templates/plugin/TestPlugin/element/breadcrumb.php", "templates/element/breadcrumb.php"),
            targetPaths()
        )
    }

    fun `test element with an unknown plugin prefix does not reach the app's element`() {
        template("element/sidebar")
        configure(template("Movie/artist", "echo \$this->element('<caret>UnknownPlugin.sidebar');"))
        assertNoGotoTargets<ElementGotoDeclarationHandler>()
    }

    private fun targetPaths(): List<String> =
        gotoTargets<ElementGotoDeclarationHandler>().map { it.containingFile.virtualFile.path.substringAfter("/src/cake5/") }

}
