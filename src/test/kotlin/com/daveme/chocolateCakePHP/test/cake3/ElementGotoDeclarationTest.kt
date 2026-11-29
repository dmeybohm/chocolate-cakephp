package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.view.ElementGotoDeclarationHandler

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

}