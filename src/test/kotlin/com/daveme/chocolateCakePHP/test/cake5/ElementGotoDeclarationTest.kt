package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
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

    fun `test ElementGotoDeclarationHandler ignores the case of the method`() {
        configure(template("Movie/artist", "\$this->Element('<caret>Director/filmography');"))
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

    fun `test goto declaration on the condition of a short ternary in element`() {
        configure(template("Movie/artist", "echo \$this->element('<caret>Director/filmography' ?: 'breadcrumb');"))
        assertGoesToFilename<ElementGotoDeclarationHandler>("filmography.php")
    }

    // One of the other plugins may be the theme:
    fun `test unprefixed element in an app template reaches an unrelated plugin's element when nothing else has it`() {
        writeFile("cake5/vendor/test/test_plugin/templates/element/sidebar.php", "<?php\necho 1;\n")
        configure(template("Movie/artist", "echo \$this->element('<caret>sidebar');"))
        assertEquals(listOf("vendor/test/test_plugin/templates/element/sidebar.php"), gotoPaths<ElementGotoDeclarationHandler>())
    }

    fun `test unprefixed element in an app template does not reach an unrelated plugin's element beside the app's`() {
        writeFile("cake5/vendor/test/test_plugin/templates/element/sidebar.php", "<?php\necho 1;\n")
        template("element/sidebar")
        configure(template("Movie/artist", "echo \$this->element('<caret>sidebar');"))
        assertEquals(listOf("templates/element/sidebar.php"), gotoPaths<ElementGotoDeclarationHandler>())
    }

    // A plugin has its own source directory, named like the app's, so the app's
    // templates are not above the plugin's view files:
    fun `test unprefixed element in a plugin template reaches the app's element`() {
        template("element/breadcrumb")
        controller("Articles", members = "public function index() {}", namespace = "Blog\\Controller",
            directory = "cake5/plugins/Blog/src5/Controller")
        configure(template("Articles/index", "echo \$this->element('<caret>breadcrumb');",
            directory = "cake5/plugins/Blog/templates"))
        assertEquals(listOf("templates/element/breadcrumb.php"), gotoPaths<ElementGotoDeclarationHandler>())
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
            gotoPaths<ElementGotoDeclarationHandler>()
        )
    }

    fun `test unprefixed element in an app template a plugin controller falls back to reaches the plugin's`() {
        controller("Movie", members = "public function artist() {}", namespace = "Blog\\Controller",
            directory = "cake5/plugins/Blog/src5/Controller")
        template("element/sidebar", directory = "cake5/plugins/Blog/templates")
        configure(template("Movie/artist", "echo \$this->element('<caret>sidebar');"))
        assertEquals(listOf("plugins/Blog/templates/element/sidebar.php"), gotoPaths<ElementGotoDeclarationHandler>())
    }

    fun `test prefixed element reaches the plugin's and falls back to the app's`() {
        template("element/breadcrumb")
        template("element/breadcrumb", directory = "cake5/vendor/test/test_plugin/templates")
        configure(template("Movie/artist", "echo \$this->element('<caret>TestPlugin.breadcrumb');"))
        assertEquals(
            listOf("vendor/test/test_plugin/templates/element/breadcrumb.php", "templates/element/breadcrumb.php"),
            gotoPaths<ElementGotoDeclarationHandler>()
        )
    }

    fun `test the app's override directory for a plugin is a target`() {
        template("element/breadcrumb")
        template("element/breadcrumb", directory = "cake5/templates/plugin/TestPlugin")
        configure(template("Movie/artist", "echo \$this->element('<caret>TestPlugin.breadcrumb');"))
        assertEquals(
            listOf("templates/plugin/TestPlugin/element/breadcrumb.php", "templates/element/breadcrumb.php"),
            gotoPaths<ElementGotoDeclarationHandler>()
        )
    }

    fun `test element with an unknown plugin prefix does not reach the app's element`() {
        template("element/sidebar")
        configure(template("Movie/artist", "echo \$this->element('<caret>UnknownPlugin.sidebar');"))
        assertNoGotoTargets<ElementGotoDeclarationHandler>()
    }

    fun `test element with an unknown plugin prefix reaches the app's element named in full`() {
        template("element/sidebar", directory = "cake5/plugins/UnknownPlugin/templates")
        template("element/UnknownPlugin.sidebar")
        configure(template("Movie/artist", "echo \$this->element('<caret>UnknownPlugin.sidebar');"))
        assertEquals(listOf("templates/element/UnknownPlugin.sidebar.php"), gotoPaths<ElementGotoDeclarationHandler>())
    }

    fun `test element with a vendor-namespaced prefix reaches the configured plugin's element`() {
        configurePlugin(CakeThreeAndLaterPluginConfig(namespace = "\\Acme\\Vendored", pluginPath = "plugins/Vendored"))
        template("element/breadcrumb", directory = "cake5/plugins/Vendored/templates")
        configure(template("Movie/artist", "echo \$this->element('<caret>Acme/Vendored.breadcrumb');"))
        assertEquals(
            listOf("plugins/Vendored/templates/element/breadcrumb.php", "templates/element/breadcrumb.php"),
            gotoPaths<ElementGotoDeclarationHandler>()
        )
    }

    fun `test element with a prefix in another case than the configured plugin's is named in full`() {
        template("element/breadcrumb", directory = "cake5/vendor/test/test_plugin/templates")
        template("element/testPlugin.breadcrumb")
        configure(template("Movie/artist", "echo \$this->element('<caret>testPlugin.breadcrumb');"))
        assertEquals(listOf("templates/element/testPlugin.breadcrumb.php"), gotoPaths<ElementGotoDeclarationHandler>())
    }

    fun `test goto declaration on an interpolated element name gives no targets`() {
        configure(template("Movie/artist", "echo \$this->element(\"Dir<caret>ector/\$name\");"))
        assertNoGotoTargets<ElementGotoDeclarationHandler>()
    }
}
