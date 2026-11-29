package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.model.TableLocatorGotoDeclarationHandler

class FetchTableTest : Cake5BaseTestCase() {

    override val controllerParent = "\\Cake\\Controller\\Controller"

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake5/src5/Controller/AppController.php",
            "cake5/src5/Controller/MovieController.php",
            "cake5/src5/Model/Table/ArticlesTable.php",
            "cake5/src5/Model/Table/MoviesTable.php",
            "cake5/src5/Model/Entity/Article.php",
            "cake5/src5/Model/Entity/Movie.php"
        )
    }

    fun `test fetchTable returns methods from the users custom namespace in a controller`() {
        myFixture.configureByText("MovieController.php", """
        <?php

        namespace App\Controller;

        use Cake\Controller\Controller;

        class MovieController extends Controller
        {
            public function artist() {
                ${'$'}result = ${'$'}this->fetchTable('Articles')-><caret>
            }
        }
        """.trimIndent())

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("myCustomArticleMethod"))
    }

    fun `test fetchTable argument can be autocompleted with quotes`() {
        myFixture.configureByText("MovieController.php", """
        <?php

        namespace App\Controller;

        use Cake\Controller\Controller;
        use Cake\ORM\TableRegistry;

        class MovieController extends Controller
        {
            public function artist() {
                ${'$'}result = ${'$'}this->fetchTable('<caret>
            }
        }
        """.trimIndent())

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("Articles"))
    }

    fun `test fetchTable argument can be autocompleted with quotes when stored in a var`() {
        myFixture.configureByText("MovieController.php", """
        <?php

        namespace App\Controller;

        use Cake\Controller\Controller;
        use Cake\ORM\TableRegistry;

        class MovieController extends Controller
        {
            public function artist() {
                ${'$'}articles = ${'$'}this->fetchTable('Articles');
                ${'$'}articles-><caret>
            }
        }
        """.trimIndent())

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("myCustomArticleMethod"))
    }

    fun `test get returns entity from associated table through fetchTable`() {
        myFixture.configureByText("MovieController.php", """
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
        """.trimIndent())

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("someArticleMethod"))
    }

    fun `test get returns entity from associated table through fetchTable with intermediate var`() {
        myFixture.configureByText("MovieController.php", """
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
        """.trimIndent())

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
