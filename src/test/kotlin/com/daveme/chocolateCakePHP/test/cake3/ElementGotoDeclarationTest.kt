package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.view.element.ElementGotoDeclarationHandler
import com.intellij.psi.PsiFile

class ElementGotoDeclarationTest : Cake3BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake3/src/Controller/AppController.php",
            "cake3/src/Controller/MovieController.php",
            "cake3/src/View/AppView.php",
            "cake3/src/Template/Movie/artist.ctp",
            "cake3/src/Template/Movie/film_director.ctp",
            "cake3/src/Template/Element/Director/filmography.ctp",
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

    // One of the other plugins may be the theme:
    fun `test unprefixed element in an app template reaches an unrelated plugin's element when nothing else has it`() {
        writeFile("cake3/vendor/test/test_plugin/src/Template/Element/sidebar.ctp", "<?php\necho 1;\n")
        configure(template("Movie/artist", "echo \$this->element('<caret>sidebar');"))
        val targets = gotoTargets<ElementGotoDeclarationHandler>().map { (it as PsiFile).virtualFile.path }
        assertEquals(1, targets.size)
        assertTrue(targets.single().contains("test_plugin"))
    }

    fun `test unprefixed element in an app template does not reach an unrelated plugin's element beside the app's`() {
        writeFile("cake3/vendor/test/test_plugin/src/Template/Element/sidebar.ctp", "<?php\necho 1;\n")
        template("Element/sidebar")
        configure(template("Movie/artist", "echo \$this->element('<caret>sidebar');"))
        val targets = gotoTargets<ElementGotoDeclarationHandler>().map { (it as PsiFile).virtualFile.path }
        assertEquals(1, targets.size)
        assertFalse(targets.single().contains("test_plugin"))
    }

    // A plugin has its own source directory, named like the app's, so the app's
    // templates are not above the plugin's view files:
    fun `test unprefixed element in a plugin template reaches the app's element`() {
        template("Element/breadcrumb")
        controller("Articles", members = "public function index() {}", namespace = "Blog\\Controller",
            directory = "cake3/plugins/Blog/src/Controller")
        configure(template("Articles/index", "echo \$this->element('<caret>breadcrumb');",
            directory = "cake3/plugins/Blog/src/Template"))
        assertEquals(listOf("src/Template/Element/breadcrumb.ctp"), gotoPaths<ElementGotoDeclarationHandler>())
    }

    fun `test unprefixed element in a plugin template reaches the plugin's element and the app's`() {
        template("Element/breadcrumb")
        controller("Articles", members = "public function index() {}", namespace = "Blog\\Controller",
            directory = "cake3/plugins/Blog/src/Controller")
        template("Element/breadcrumb", directory = "cake3/plugins/Blog/src/Template")
        configure(template("Articles/index", "echo \$this->element('<caret>breadcrumb');",
            directory = "cake3/plugins/Blog/src/Template"))
        assertEquals(
            listOf("plugins/Blog/src/Template/Element/breadcrumb.ctp", "src/Template/Element/breadcrumb.ctp"),
            gotoPaths<ElementGotoDeclarationHandler>()
        )
    }

    fun `test unprefixed element in an app template a plugin controller falls back to reaches the plugin's`() {
        controller("Movie", members = "public function artist() {}", namespace = "Blog\\Controller",
            directory = "cake3/plugins/Blog/src/Controller")
        template("Element/sidebar", directory = "cake3/plugins/Blog/src/Template")
        configure(template("Movie/artist", "echo \$this->element('<caret>sidebar');"))
        assertEquals(listOf("plugins/Blog/src/Template/Element/sidebar.ctp"), gotoPaths<ElementGotoDeclarationHandler>())
    }

    fun `test prefixed element reaches the plugin's and falls back to the app's`() {
        template("Element/breadcrumb")
        template("Element/breadcrumb", directory = "cake3/vendor/test/test_plugin/src/Template")
        configure(template("Movie/artist", "echo \$this->element('<caret>TestPlugin.breadcrumb');"))
        assertEquals(
            listOf("vendor/test/test_plugin/src/Template/Element/breadcrumb.ctp", "src/Template/Element/breadcrumb.ctp"),
            gotoPaths<ElementGotoDeclarationHandler>()
        )
    }

    fun `test the app's override directory for a plugin is a target`() {
        template("Element/breadcrumb")
        template("Element/breadcrumb", directory = "cake3/src/Template/Plugin/TestPlugin")
        configure(template("Movie/artist", "echo \$this->element('<caret>TestPlugin.breadcrumb');"))
        assertEquals(
            listOf("src/Template/Plugin/TestPlugin/Element/breadcrumb.ctp", "src/Template/Element/breadcrumb.ctp"),
            gotoPaths<ElementGotoDeclarationHandler>()
        )
    }

    fun `test element with an unknown plugin prefix reaches the app's element named in full`() {
        template("Element/sidebar", directory = "cake3/plugins/UnknownPlugin/src/Template")
        template("Element/UnknownPlugin.sidebar")
        configure(template("Movie/artist", "echo \$this->element('<caret>UnknownPlugin.sidebar');"))
        assertEquals(listOf("src/Template/Element/UnknownPlugin.sidebar.ctp"), gotoPaths<ElementGotoDeclarationHandler>())
    }

    fun `test goto declaration on an interpolated element name gives no targets`() {
        configure(template("Movie/artist", "echo \$this->element(\"Dir<caret>ector/\$name\");"))
        assertNoGotoTargets<ElementGotoDeclarationHandler>()
    }
}
