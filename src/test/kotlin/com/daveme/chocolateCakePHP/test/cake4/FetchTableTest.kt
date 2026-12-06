package com.daveme.chocolateCakePHP.test.cake4

import com.daveme.chocolateCakePHP.model.TableLocatorGotoDeclarationHandler

class FetchTableTest : Cake4BaseTestCase() {

    override val controllerParent = "\\Cake\\Controller\\Controller"

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake4/src4/Controller/AppController.php",
            "cake4/src4/Controller/MovieController.php",
            "cake4/src4/Model/Table/ArticlesTable.php",
            "cake4/src4/Model/Table/MoviesTable.php",
            "cake4/src4/Model/Entity/Article.php",
            "cake4/src4/Model/Entity/Movie.php"
        )
    }

    fun `test fetchTable returns methods from the users custom namespace in a controller`() {
        configure(controller(
            action = "artist", parent = "Controller", uses = listOf("Cake\\Controller\\Controller"),
            body = """${'$'}result = ${'$'}this->fetchTable('Articles')-><caret>""",
        ))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("myCustomArticleMethod"))
    }

    fun `test fetchTable argument can be autocompleted with quotes`() {
        configure(controller(
            action = "artist", parent = "Controller", uses = listOf("Cake\\Controller\\Controller", "Cake\\ORM\\TableRegistry"),
            body = """${'$'}result = ${'$'}this->fetchTable('<caret>""",
        ))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("Articles"))
    }

    fun `test fetchTable argument can be autocompleted with quotes when stored in a var`() {
        configure(controller(
            action = "artist", parent = "Controller", uses = listOf("Cake\\Controller\\Controller", "Cake\\ORM\\TableRegistry"),
            body = """
                ${'$'}articles = ${'$'}this->fetchTable('Articles');
                ${'$'}articles-><caret>
                """.trimIndent(),
        ))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("myCustomArticleMethod"))
    }

    fun `test get returns entity from associated table through fetchTable`() {
        configure(writeFile("MovieController.php", """
        <?php

        namespace App\Controller;

        use Cake\Controller\Controller;

        class MovieController extends Controller
        {
            public function view(${'$'}id) {
                ${'$'}article = ${'$'}this->fetchTable('Movies')->Articles->get(${'$'}id);
                ${'$'}article-><caret>
            }
        }
        """.trimIndent()))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("someArticleMethod"))
    }

    fun `test get returns entity from associated table through fetchTable with intermediate var`() {
        configure(writeFile("MovieController.php", """
        <?php

        namespace App\Controller;

        use Cake\Controller\Controller;

        class MovieController extends Controller
        {
            public function view(${'$'}id) {
                ${'$'}movies = ${'$'}this->fetchTable('Movies');
                ${'$'}article = ${'$'}movies->Articles->get(${'$'}id);
                ${'$'}article-><caret>
            }
        }
        """.trimIndent()))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("someArticleMethod"))
    }

    //
    // GotoDeclaration tests
    //

    fun `test goto declaration from fetchTable in controller`() {
        configure(controller(action = "filmDirector", body = """
            ${'$'}moviesTable = ${'$'}this->fetchTable('<caret>Movies');
            ${'$'}this->set(compact('moviesTable'));
        """.trimIndent()))
        assertGoesToTableClass<TableLocatorGotoDeclarationHandler>("MoviesTable")
    }

    fun `test goto declaration does not work on other methods`() {
        configure(controller(body = """
            ${'$'}obj = new SomeOtherObject();
            ${'$'}result = ${'$'}obj->fetchTable('<caret>Movies');
        """.trimIndent()))
        assertNoGotoTargets<TableLocatorGotoDeclarationHandler>()
    }

    fun `test goto declaration handles non-existent table gracefully`() {
        configure(controller(body = "\$nonExistent = \$this->fetchTable('<caret>NonExistentTable');"))
        assertNoGotoTargets<TableLocatorGotoDeclarationHandler>()
    }
}
