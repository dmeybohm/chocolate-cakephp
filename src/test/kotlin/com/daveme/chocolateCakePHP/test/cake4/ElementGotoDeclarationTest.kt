package com.daveme.chocolateCakePHP.test.cake4

import com.daveme.chocolateCakePHP.view.element.ElementGotoDeclarationHandler
import com.intellij.psi.PsiFile

class ElementGotoDeclarationTest : Cake4BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake4/src4/Controller/AppController.php",
            "cake4/src4/Controller/MovieController.php",
            "cake4/src4/View/AppView.php",
            "cake4/templates/Movie/artist.php",
            "cake4/templates/Movie/film_director.php",
            "cake4/templates/Movie/element_with_params.php",
            "cake4/templates/element/Director/filmography.php",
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

    fun `test ElementGotoDeclarationHandler can go to element calls with parameters`() {
        configure(template("Movie/element_with_params", "\$this->element('<caret>Director/filmography', ['director' => \$someDirector]);"))
        assertGoesToFilename<ElementGotoDeclarationHandler>("filmography.php")
    }

    // One of the other plugins may be the theme:
    fun `test unprefixed element in an app template reaches an unrelated plugin's element when nothing else has it`() {
        writeFile("cake4/vendor/test/test_plugin/templates/element/sidebar.php", "<?php\necho 1;\n")
        configure(template("Movie/artist", "echo \$this->element('<caret>sidebar');"))
        val targets = gotoTargets<ElementGotoDeclarationHandler>().map { (it as PsiFile).virtualFile.path }
        assertEquals(1, targets.size)
        assertTrue(targets.single().contains("test_plugin"))
    }

    fun `test unprefixed element in an app template does not reach an unrelated plugin's element beside the app's`() {
        writeFile("cake4/vendor/test/test_plugin/templates/element/sidebar.php", "<?php\necho 1;\n")
        template("element/sidebar")
        configure(template("Movie/artist", "echo \$this->element('<caret>sidebar');"))
        val targets = gotoTargets<ElementGotoDeclarationHandler>().map { (it as PsiFile).virtualFile.path }
        assertEquals(1, targets.size)
        assertFalse(targets.single().contains("test_plugin"))
    }

    // A plugin has its own source directory, named like the app's, so the app's
    // templates are not above the plugin's view files:
    fun `test unprefixed element in a plugin template reaches the app's element`() {
        template("element/breadcrumb")
        controller("Articles", members = "public function index() {}", namespace = "Blog\\Controller",
            directory = "cake4/plugins/Blog/src4/Controller")
        configure(template("Articles/index", "echo \$this->element('<caret>breadcrumb');",
            directory = "cake4/plugins/Blog/templates"))
        assertEquals(listOf("templates/element/breadcrumb.php"), gotoPaths<ElementGotoDeclarationHandler>())
    }

    fun `test unprefixed element in a plugin template reaches the plugin's element and the app's`() {
        template("element/breadcrumb")
        controller("Articles", members = "public function index() {}", namespace = "Blog\\Controller",
            directory = "cake4/plugins/Blog/src4/Controller")
        template("element/breadcrumb", directory = "cake4/plugins/Blog/templates")
        configure(template("Articles/index", "echo \$this->element('<caret>breadcrumb');",
            directory = "cake4/plugins/Blog/templates"))
        assertEquals(
            listOf("plugins/Blog/templates/element/breadcrumb.php", "templates/element/breadcrumb.php"),
            gotoPaths<ElementGotoDeclarationHandler>()
        )
    }

    fun `test unprefixed element in an app template a plugin controller falls back to reaches the plugin's`() {
        controller("Movie", members = "public function artist() {}", namespace = "Blog\\Controller",
            directory = "cake4/plugins/Blog/src4/Controller")
        template("element/sidebar", directory = "cake4/plugins/Blog/templates")
        configure(template("Movie/artist", "echo \$this->element('<caret>sidebar');"))
        assertEquals(listOf("plugins/Blog/templates/element/sidebar.php"), gotoPaths<ElementGotoDeclarationHandler>())
    }

    fun `test prefixed element reaches the plugin's and falls back to the app's`() {
        template("element/breadcrumb")
        template("element/breadcrumb", directory = "cake4/vendor/test/test_plugin/templates")
        configure(template("Movie/artist", "echo \$this->element('<caret>TestPlugin.breadcrumb');"))
        assertEquals(
            listOf("vendor/test/test_plugin/templates/element/breadcrumb.php", "templates/element/breadcrumb.php"),
            gotoPaths<ElementGotoDeclarationHandler>()
        )
    }

    fun `test the app's override directory for a plugin is a target`() {
        template("element/breadcrumb")
        template("element/breadcrumb", directory = "cake4/templates/plugin/TestPlugin")
        configure(template("Movie/artist", "echo \$this->element('<caret>TestPlugin.breadcrumb');"))
        assertEquals(
            listOf("templates/plugin/TestPlugin/element/breadcrumb.php", "templates/element/breadcrumb.php"),
            gotoPaths<ElementGotoDeclarationHandler>()
        )
    }

    fun `test element with an unknown plugin prefix reaches the app's element named in full`() {
        template("element/sidebar", directory = "cake4/plugins/UnknownPlugin/templates")
        template("element/UnknownPlugin.sidebar")
        configure(template("Movie/artist", "echo \$this->element('<caret>UnknownPlugin.sidebar');"))
        assertEquals(listOf("templates/element/UnknownPlugin.sidebar.php"), gotoPaths<ElementGotoDeclarationHandler>())
    }

    fun `test goto declaration on an interpolated element name gives no targets`() {
        configure(template("Movie/artist", "echo \$this->element(\"Dir<caret>ector/\$name\");"))
        assertNoGotoTargets<ElementGotoDeclarationHandler>()
    }
}
