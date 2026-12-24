package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.core.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.view.element.ElementGotoDeclarationHandler

class ElementGotoDeclarationTest : Cake2BaseTestCase() {

    override fun setUpTestFiles() {
        configurePlugin(CakeTwoPluginConfig(pluginName = "Blog", pluginPath = "app/Plugin/Blog"))
        myFixture.configureByFiles(
            "cake2/app/Controller/AppController.php",
            "cake2/app/Controller/MovieController.php",
            "cake2/app/View/AppView.php",
            "cake2/app/View/Movie/artist.ctp",
            "cake2/app/View/Movie/film_director.ctp",
            "cake2/app/View/Elements/Director/filmography.ctp",
            "cake2/app/View/Elements/Flash/default.ctp",
        )
    }

    fun `test ElementGotoDeclarationHandler can go to render calls`() {
        configure(template("Movie/artist", "\$this->element('<caret>Director/filmography');"))
        assertGoesToFilename<ElementGotoDeclarationHandler>("filmography.ctp")
    }

    fun `test ElementGotoDeclarationHandler does not go to render calls on other objects`() {
        configure(template("Movie/artist", """
        ${'$'}obj = new SomeOtherObject();
        ${'$'}obj->element('<caret>Director/filmography');
        """.trimIndent()))
        assertNoGotoTargets<ElementGotoDeclarationHandler>()
    }

    fun `test goto declaration on true branch of ternary in element`() {
        configure(template("Movie/artist", "echo \$this->element(\$compact ? '<caret>Director/filmography' : 'Flash/default');"))
        assertGoesToFilename<ElementGotoDeclarationHandler>("filmography.ctp")
    }

    fun `test goto declaration on false branch of ternary in element`() {
        configure(template("Movie/artist", "echo \$this->element(\$compact ? 'Director/filmography' : '<caret>Flash/default');"))
        assertGoesToFilename<ElementGotoDeclarationHandler>("default.ctp")
    }

    fun `test goto declaration on match arm in element`() {
        configure(template("Movie/artist", """
        echo ${'$'}this->element(match (${'$'}mode) {
            'full' => '<caret>Director/filmography',
            default => 'Flash/default',
        });
        """.trimIndent()))
        assertGoesToFilename<ElementGotoDeclarationHandler>("filmography.ctp")
    }

    fun `test goto declaration on ternary condition literal in element does not navigate`() {
        configure(template("Movie/artist", "echo \$this->element((\$mode === 'Director/<caret>filmography') ? 'Flash/default' : 'Flash/default');"))
        assertNoGotoTargets<ElementGotoDeclarationHandler>()
    }

    fun `test goto declaration on the condition of a short ternary in element`() {
        configure(template("Movie/artist", "echo \$this->element('<caret>Director/filmography' ?: 'Flash/default');"))
        assertGoesToFilename<ElementGotoDeclarationHandler>("filmography.ctp")
    }

    fun `test unprefixed element in an app template does not reach an unrelated plugin's element`() {
        writeFile("cake2/app/Plugin/Blog/View/Elements/sidebar.ctp", "<?php\necho 1;\n")
        configure(template("Movie/artist", "echo \$this->element('<caret>sidebar');"))
        assertNoGotoTargets<ElementGotoDeclarationHandler>()
    }

    fun `test unprefixed element in a plugin template reaches the app's element`() {
        template("Elements/breadcrumb")
        controller("Articles", members = "public function index() {}", namespace = null,
            directory = "cake2/app/Plugin/Blog/Controller")
        configure(template("Articles/index", "echo \$this->element('<caret>breadcrumb');",
            directory = "cake2/app/Plugin/Blog/View"))
        assertEquals(listOf("app/View/Elements/breadcrumb.ctp"), gotoPaths<ElementGotoDeclarationHandler>())
    }

    fun `test unprefixed element in a plugin template reaches the plugin's element and the app's`() {
        template("Elements/breadcrumb")
        controller("Articles", members = "public function index() {}", namespace = null,
            directory = "cake2/app/Plugin/Blog/Controller")
        template("Elements/breadcrumb", directory = "cake2/app/Plugin/Blog/View")
        configure(template("Articles/index", "echo \$this->element('<caret>breadcrumb');",
            directory = "cake2/app/Plugin/Blog/View"))
        assertEquals(
            listOf("app/Plugin/Blog/View/Elements/breadcrumb.ctp", "app/View/Elements/breadcrumb.ctp"),
            gotoPaths<ElementGotoDeclarationHandler>()
        )
    }

    fun `test unprefixed element in an app template a plugin controller falls back to reaches the plugin's`() {
        controller("Movie", members = "public function artist() {}", namespace = null,
            directory = "cake2/app/Plugin/Blog/Controller")
        template("Elements/sidebar", directory = "cake2/app/Plugin/Blog/View")
        configure(template("Movie/artist", "echo \$this->element('<caret>sidebar');"))
        assertEquals(listOf("app/Plugin/Blog/View/Elements/sidebar.ctp"), gotoPaths<ElementGotoDeclarationHandler>())
    }

    fun `test prefixed element reaches the plugin's and falls back to the app's`() {
        template("Elements/breadcrumb")
        template("Elements/breadcrumb", directory = "cake2/app/Plugin/Blog/View")
        configure(template("Movie/artist", "echo \$this->element('<caret>Blog.breadcrumb');"))
        assertEquals(
            listOf("app/Plugin/Blog/View/Elements/breadcrumb.ctp", "app/View/Elements/breadcrumb.ctp"),
            gotoPaths<ElementGotoDeclarationHandler>()
        )
    }

    fun `test the app's override directory for a plugin is a target`() {
        template("Elements/breadcrumb")
        template("Elements/breadcrumb", directory = "cake2/app/View/Plugin/Blog")
        configure(template("Movie/artist", "echo \$this->element('<caret>Blog.breadcrumb');"))
        assertEquals(
            listOf("app/View/Plugin/Blog/Elements/breadcrumb.ctp", "app/View/Elements/breadcrumb.ctp"),
            gotoPaths<ElementGotoDeclarationHandler>()
        )
    }

    fun `test element with an unknown plugin prefix reaches the app's element named in full`() {
        template("Elements/sidebar", directory = "cake2/app/Plugin/UnknownPlugin/View")
        template("Elements/UnknownPlugin.sidebar")
        configure(template("Movie/artist", "echo \$this->element('<caret>UnknownPlugin.sidebar');"))
        assertEquals(listOf("app/View/Elements/UnknownPlugin.sidebar.ctp"), gotoPaths<ElementGotoDeclarationHandler>())
    }

    fun `test goto declaration on an interpolated element name gives no targets`() {
        configure(template("Movie/artist", "echo \$this->element(\"Dir<caret>ector/\$name\");"))
        assertNoGotoTargets<ElementGotoDeclarationHandler>()
    }
}
