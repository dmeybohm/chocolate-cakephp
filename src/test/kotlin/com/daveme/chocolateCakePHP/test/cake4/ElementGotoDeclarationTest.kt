package com.daveme.chocolateCakePHP.test.cake4

import com.daveme.chocolateCakePHP.view.ElementGotoDeclarationHandler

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

}