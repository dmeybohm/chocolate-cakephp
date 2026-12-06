package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.model.TableLocatorGotoDeclarationHandler

class GetTableLocatorTest : Cake3BaseTestCase() {

    override val controllerParent = "\\Cake\\Controller\\Controller"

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

    fun `test TableLocator get returns methods from the users custom namespace`() {
        configure(writeFile("MovieController.php", """
        <?php

        namespace App\Controller;

        use Cake\Controller\Controller;
        use Cake\ORM\Locator\LocatorAwareTrait;

        class LocatorTester {
            use LocatorAwareTrait;
        }

        class MovieController extends Controller
        {
            public function artist() {
                ${'$'}locator = new LocatorTester();
                ${'$'}locator->getTableLocator()->get('Articles')-><caret>
            }
        }
        """.trimIndent()))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("myCustomArticleMethod"))
    }

    fun `test TableLocator get returns methods from the users custom namespace when stored in a variable`() {
        configure(writeFile("MovieController.php", """
        <?php

        namespace App\Controller;

        use Cake\Controller\Controller;
        use Cake\ORM\Locator\LocatorAwareTrait;

        class LocatorTester {
            use LocatorAwareTrait;
        }

        class MovieController extends Controller
        {
            public function artist() {
                ${'$'}tester = new LocatorTester();
                ${'$'}locator = ${'$'}tester->getTableLocator();
                ${'$'}locator->get('Articles')-><caret>
            }
        }
        """.trimIndent()))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("myCustomArticleMethod"))
    }

    fun `test TableRegistry from getTableLocator method can be autocompleted with quotes and saved in a variable`() {
        configure(controller(
            action = "artist", parent = "Controller", uses = listOf("Cake\\Controller\\Controller", "Cake\\ORM\\TableRegistry"),
            body = """
                ${'$'}locator = ${'$'}this->getTableLocator();
                ${'$'}result = ${'$'}locator->get('<caret>
                """.trimIndent(),
        ))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("Articles"))
    }

    fun `test types from TableRegistry from getTableLocator method can be determined when saved in a variable`() {
        configure(controller(
            action = "artist", parent = "Controller", uses = listOf("Cake\\Controller\\Controller", "Cake\\ORM\\TableRegistry"),
            body = """
                ${'$'}locator = ${'$'}this->getTableLocator();
                ${'$'}result = ${'$'}locator->get('Articles')-><caret>
                """.trimIndent(),
        ))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("myCustomArticleMethod"))
    }

    fun `test TableRegistry from getTableLocator method can be autocompleted with quotes inline`() {
        configure(controller(
            action = "artist", parent = "Controller", uses = listOf("Cake\\Controller\\Controller", "Cake\\ORM\\TableRegistry"),
            body = """${'$'}locator = ${'$'}this->getTableLocator()->get('<caret>""",
        ))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("Articles"))
    }

    fun `test types from getTableLocator method can be autocompleted when inline`() {
        configure(controller(
            action = "artist", parent = "Controller", uses = listOf("Cake\\Controller\\Controller", "Cake\\ORM\\TableRegistry"),
            body = """${'$'}locator = ${'$'}this->getTableLocator()->get('Articles')-><caret>""",
        ))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("myCustomArticleMethod"))
    }

    fun `test get returns entity from associated table through getTableLocator`() {
        configure(writeFile("MovieController.php", """
        <?php

        namespace App\Controller;

        use Cake\Controller\Controller;

        class MovieController extends Controller
        {
            public function view(${'$'}id) {
                ${'$'}article = ${'$'}this->getTableLocator()->get('Movies')->Articles->get(${'$'}id);
                ${'$'}article-><caret>
            }
        }
        """.trimIndent()))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("someArticleMethod"))
    }

    fun `test get returns entity from associated table through getTableLocator with intermediate var`() {
        configure(writeFile("MovieController.php", """
        <?php

        namespace App\Controller;

        use Cake\Controller\Controller;

        class MovieController extends Controller
        {
            public function view(${'$'}id) {
                ${'$'}movies = ${'$'}this->getTableLocator()->get('Movies');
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

    fun `test goto declaration from getTableLocator get method`() {
        configure(controller(body = "\$articlesTable = \$this->getTableLocator()->get('<caret>Articles');"))
        assertGoesToTableClass<TableLocatorGotoDeclarationHandler>("ArticlesTable")
    }

    fun `test goto declaration does not work on other methods`() {
        configure(controller(body = """
            ${'$'}obj = new SomeOtherObject();
            ${'$'}result = ${'$'}obj->get('<caret>Movies');
        """.trimIndent()))
        assertNoGotoTargets<TableLocatorGotoDeclarationHandler>()
    }

    fun `test goto declaration does not work on non-get methods on TableLocator`() {
        configure(controller(body = "\$result = \$this->getTableLocator()->someOtherMethod('<caret>Movies');"))
        assertNoGotoTargets<TableLocatorGotoDeclarationHandler>()
    }

    fun `test goto declaration handles non-existent table gracefully`() {
        configure(controller(body = "\$nonExistent = \$this->getTableLocator()->get('<caret>NonExistentTable');"))
        assertNoGotoTargets<TableLocatorGotoDeclarationHandler>()
    }
}
