package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.model.TableLocatorGotoDeclarationHandler

class StaticTableRegistryGetTest : Cake3BaseTestCase() {

    override val controllerParent = "Controller"

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake3/src/Controller/AppController.php",
            "cake3/src/Controller/MovieController.php",
            "cake3/src/Model/Table/ArticlesTable.php",
            "cake3/src/Model/Table/MoviesTable.php",
            "cake3/src/Model/Entity/Article.php",
            "cake3/src/Model/Entity/Movie.php"
        )
    }

    fun `test TableRegistry get static method returns the correct type`() {
        configure(controller(
            action = "artist", uses = listOf("Cake\\Controller\\Controller", "Cake\\ORM\\TableRegistry"),
            body = """TableRegistry::get('Articles')-><caret>""",
        ))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("myCustomArticleMethod"))
    }

    fun `test static TableRegistry get returns methods from the users custom table entity with intermediate var`() {
        configure(controller(
            action = "artist", uses = listOf("Cake\\Controller\\Controller", "Cake\\ORM\\TableRegistry"),
            body = """
                ${'$'}articles = TableRegistry::get('Articles');
                ${'$'}articles-><caret>
                """.trimIndent(),
        ))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("myCustomArticleMethod"))
    }

    fun `test TableRegistry static method argument can be autocompleted with quotes`() {
        configure(controller(
            action = "artist", uses = listOf("Cake\\Controller\\Controller", "Cake\\ORM\\TableRegistry"),
            body = """${'$'}result = TableRegistry::get('<caret>""",
        ))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("Articles"))
    }

    fun `test get returns entity`() {
        configure(writeFile("MovieController.php", """
        <?php

        namespace App\Controller;

        use Cake\Controller\Controller;
        use Cake\ORM\TableRegistry;

        class MovieController extends Controller
        {
            public function view(${'$'}id) {
                ${'$'}movie = TableRegistry::get('Movies')->get(${'$'}id);
                ${'$'}movie-><caret>
            }
        }
        """.trimIndent()))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("someMovieMethod"))
    }

    fun `test get returns entity from associated table`() {
        configure(writeFile("MovieController.php", """
        <?php

        namespace App\Controller;

        use Cake\Controller\Controller;
        use Cake\ORM\TableRegistry;

        class MovieController extends Controller
        {
            public function view(${'$'}id) {
                ${'$'}article = TableRegistry::get('Movies')->Articles->get(${'$'}id);
                ${'$'}article-><caret>
            }
        }
        """.trimIndent()))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("someArticleMethod"))
    }

    fun `test get returns entity from associated table through TableRegistry`() {
        configure(writeFile("MovieController.php", """
        <?php

        namespace App\Controller;

        use Cake\Controller\Controller;
        use Cake\ORM\TableRegistry;

        class MovieController extends Controller
        {
            public function view(${'$'}id) {
                ${'$'}article = TableRegistry::get('Movies')
                    ->Articles
                    ->get(${'$'}id);
                ${'$'}article-><caret>
            }
        }
        """.trimIndent()))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("someArticleMethod"))
    }

    fun `test get returns entity from associated table through TableRegistry and intermediate var`() {
        configure(writeFile("MovieController.php", """
        <?php

        namespace App\Controller;

        use Cake\Controller\Controller;
        use Cake\ORM\TableRegistry;

        class MovieController extends Controller
        {
            public function view(${'$'}id) {
                ${'$'}movies = TableRegistry::get('Movies');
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

    fun `test goto declaration from static TableRegistry get method`() {
        configure(writeFile("cake3/src/Controller/MovieController.php", """
        <?php
        namespace App\Controller;

        use Cake\Controller\Controller;
        use Cake\ORM\TableRegistry;

        class MovieController extends Controller
        {
            public function index() {
                ${'$'}moviesTable = TableRegistry::get('<caret>Movies');
            }
        }
        """.trimIndent()))
        assertGoesToTableClass<TableLocatorGotoDeclarationHandler>("MoviesTable")
    }
}
