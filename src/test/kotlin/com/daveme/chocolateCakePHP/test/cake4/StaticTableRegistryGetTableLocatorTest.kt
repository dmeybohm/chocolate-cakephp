package com.daveme.chocolateCakePHP.test.cake4

import com.daveme.chocolateCakePHP.model.TableLocatorGotoDeclarationHandler

class StaticTableRegistryGetTableLocatorTest : Cake4BaseTestCase() {

    override val controllerParent = "Controller"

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

    fun `test static TableLocator get returns methods from the users custom namespace`() {
        configure(controller(
            action = "artist", uses = listOf("Cake\\Controller\\Controller", "Cake\\ORM\\TableRegistry"),
            body = """TableRegistry::getTableLocator()->get('Articles')-><caret>""",
        ))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("myCustomArticleMethod"))
    }

    fun `test TableRegistry static method argument can be autocompleted with quotes`() {
        configure(controller(
            action = "artist", uses = listOf("Cake\\Controller\\Controller", "Cake\\ORM\\TableRegistry"),
            body = """${'$'}result = TableRegistry::getTableLocator()->get('<caret>""",
        ))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("Articles"))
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
                ${'$'}article = TableRegistry::getTableLocator()
                    ->get('Movies')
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

    fun `test get returns entity from associated table through TableRegistry and intermediate var1`() {
        configure(writeFile("MovieController.php", """
        <?php

        namespace App\Controller;

        use Cake\Controller\Controller;
        use Cake\ORM\TableRegistry;

        class MovieController extends Controller
        {
            public function view(${'$'}id) {
                ${'$'}movies = TableRegistry::getTableLocator()->get('Movies');
                ${'$'}article = ${'$'}movies->Articles->get(${'$'}id);
                ${'$'}article-><caret>
            }
        }
        """.trimIndent()))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("someArticleMethod"))
    }

    fun `test get returns entity from associated table through TableRegistry and intermediate var2`() {
        configure(writeFile("MovieController.php", """
        <?php

        namespace App\Controller;

        use Cake\Controller\Controller;
        use Cake\ORM\TableRegistry;

        class MovieController extends Controller
        {
            public function view(${'$'}id) {
                ${'$'}locator = TableRegistry::getTableLocator();
                ${'$'}movies = ${'$'}locator->get('Movies')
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

    fun `test goto declaration from TableRegistry getTableLocator get method`() {
        configure(writeFile("cake4/src4/Controller/MovieController.php", """
        <?php
        namespace App\Controller;

        use Cake\Controller\Controller;
        use Cake\ORM\TableRegistry;

        class MovieController extends Controller
        {
            public function index() {
                ${'$'}articlesTable = TableRegistry::getTableLocator()->get('<caret>Articles');
            }
        }
        """.trimIndent()))
        assertGoesToTableClass<TableLocatorGotoDeclarationHandler>("ArticlesTable")
    }
}
