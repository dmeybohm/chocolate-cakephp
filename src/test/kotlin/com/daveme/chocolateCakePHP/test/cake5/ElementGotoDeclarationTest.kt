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

}
