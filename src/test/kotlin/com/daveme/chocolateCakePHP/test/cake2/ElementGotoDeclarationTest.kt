package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.view.ElementGotoDeclarationHandler

class ElementGotoDeclarationTest : Cake2BaseTestCase() {

    override fun setUpTestFiles() {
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

    fun `test goto declaration on ternary condition literal in element does not navigate`() {
        configure(template("Movie/artist", "echo \$this->element((\$mode === 'Director/<caret>filmography') ? 'Flash/default' : 'Flash/default');"))
        assertNoGotoTargets<ElementGotoDeclarationHandler>()
    }

}
