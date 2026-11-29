package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.test.configureByFilePathAndText
import com.intellij.codeInsight.lookup.LookupElementPresentation

class ContainCompletionTest : Cake3BaseTestCase() {

    override val controllerParent = "\\Cake\\Controller\\Controller"

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake3/src/Controller/AppController.php",
            "cake3/src/Controller/ArticleController.php",
            "cake3/src/Model/Table/ArticlesTable.php",
            "cake3/src/Model/Table/AuthorsTable.php",
            "cake3/src/Model/Table/CommentsTable.php",
            "cake3/src/Model/Table/MoviesTable.php",
            "cake3/src/Model/Table/RatingsTable.php",
            "cake3/src/Model/Table/ReviewsTable.php",
            "cake3/src/Model/Table/UsersTable.php",
            "cake3/vendor/test/test_plugin/src/Model/Table/PluginItemsTable.php",
            "cake3/vendor/test/test_plugin/src/Model/Table/RatingsTable.php"
        )
    }

    fun `test completing table names in contain string parameter`() {
        val result = completionsInController(name = "Article", body = """
            ${'$'}articles = ${'$'}this->getTableLocator()->get('Articles');
            ${'$'}query = ${'$'}articles->find();
            ${'$'}query->contain('<caret>');
        """.trimIndent())
        assertTrue(result.contains("Articles"))
        assertTrue(result.contains("Authors"))
        assertTrue(result.contains("Comments"))
        assertTrue(result.contains("Movies"))
    }

    fun `test completing table names in contain array parameter`() {
        val result = completionsInController(name = "Article", body = """
            ${'$'}articles = ${'$'}this->getTableLocator()->get('Articles');
            ${'$'}query = ${'$'}articles->find();
            ${'$'}query->contain(['<caret>']);
        """.trimIndent())
        assertTrue(result.contains("Articles"))
        assertTrue(result.contains("Authors"))
        assertTrue(result.contains("Comments"))
    }

    fun `test completing second element in array`() {
        val result = completionsInController(name = "Article", body = """
            ${'$'}articles = ${'$'}this->getTableLocator()->get('Articles');
            ${'$'}query = ${'$'}articles->find();
            ${'$'}query->contain(['Authors', '<caret>']);
        """.trimIndent())
        assertTrue(result.contains("Articles"))
        assertTrue(result.contains("Comments"))
    }

    fun `test contain completion from query find method`() {
        val result = completionsInController(name = "Article", body = """
            ${'$'}articles = ${'$'}this->getTableLocator()->get('Articles');
            ${'$'}articles->find()->contain('<caret>');
        """.trimIndent())
        assertTrue(result.contains("Authors"))
        assertTrue(result.contains("Comments"))
    }

    fun `test completing plugin table names in contain`() {
        val result = completionsInController(name = "Article", body = """
            ${'$'}articles = ${'$'}this->getTableLocator()->get('Articles');
            ${'$'}query = ${'$'}articles->find();
            ${'$'}query->contain('<caret>');
        """.trimIndent())
        assertTrue(result.contains("PluginItems"))
    }

    fun `test contain completion in custom finder method`() {
        myFixture.configureByFilePathAndText("cake3/src/Model/Table/ArticlesTable.php", """
        <?php
        namespace App\Model\Table;

        use Cake\ORM\Query;
        use Cake\ORM\Table;

        class ArticlesTable extends Table
        {
            public function findTopRated(Query ${'$'}query): Query
            {
                return ${'$'}query->contain('<caret>');
            }
        }
        """.trimIndent())

        val result = completions()
        assertTrue(result.contains("Articles"))
        assertTrue(result.contains("Authors"))
        assertTrue(result.contains("Comments"))
        assertTrue(result.contains("Movies"))
    }

    private fun assertOffersOnlyReviewsAssociations(result: List<String>) {
        assertSameElements(result, "Movies", "Authors", "Ratings", "Editors", "Comments")
    }

    fun `test contain offers the configured aliases of the receiver`() {
        val result = completionsInController("\$this->getTableLocator()->get('Reviews')->find()->contain('<caret>');", name = "Article")
        assertOffersOnlyReviewsAssociations(result)

        val authors = myFixture.lookupElements!!.first { it.lookupString == "Authors" }
        val presentation = LookupElementPresentation()
        authors.renderElement(presentation)
        assertEquals("UsersTable", presentation.typeText)
    }

    fun `test contain on a controller table property offers its aliases`() {
        assertOffersOnlyReviewsAssociations(completionsInController("\$this->Reviews->find()->contain('<caret>');", name = "Article"))
    }

    fun `test contain on a query from an association chain offers its aliases`() {
        assertOffersOnlyReviewsAssociations(completionsInController("\$this->Movies->Reviews->find()->contain('<caret>');", name = "Article"))
    }

    fun `test contain after another query method keeps the receiver`() {
        assertOffersOnlyReviewsAssociations(
            completionsInController("\$this->getTableLocator()->get('Reviews')->find()->matching('Authors')->contain('<caret>');", name = "Article")
        )
    }

    fun `test each association path method offers the aliases`() {
        for (method in listOf("matching", "notMatching", "innerJoinWith", "leftJoinWith")) {
            assertOffersOnlyReviewsAssociations(
                completionsInController("\$this->getTableLocator()->get('Reviews')->find()->$method('<caret>');", name = "Article")
            )
        }
    }

    fun `test dotted path offers the associations of the hop`() {
        val result = completionsInController("\$this->getTableLocator()->get('Reviews')->find()->contain('Authors.<caret>');", name = "Article")
        assertSameElements(result, "Profiles", "Reviews")
    }

    fun `test dotted path matches and inserts only the last segment`() {
        insertedCompletionInController("\$this->getTableLocator()->get('Reviews')->find()->contain('Authors.Pro<caret>');", name = "Article")
        myFixture.checkResult("""
        <?php
        namespace App\Controller;

        class ArticleController extends \Cake\Controller\Controller
        {
            public function index()
            {
                ${'$'}this->getTableLocator()->get('Reviews')->find()->contain('Authors.Profiles');
            }
        }

        """.trimIndent())
    }

    fun `test dotted path through an unconfigured table offers the convention list`() {
        val result = completionsInController("\$this->getTableLocator()->get('Reviews')->find()->contain('Comments.<caret>');", name = "Article")
        assertTrue(result.contains("Articles"))
        assertTrue(result.contains("Users"))
    }

    fun `test dotted path through an unknown association offers nothing`() {
        assertNoCompletionsInController("\$this->getTableLocator()->get('Reviews')->find()->contain('Missing.<caret>');", name = "Article")
    }

    fun `test dotted path through an undeclared association offers nothing`() {
        assertNoCompletionsInController("\$this->getTableLocator()->get('Reviews')->find()->contain('Articles.<caret>');", name = "Article")
    }

    fun `test array key offers the aliases`() {
        assertOffersOnlyReviewsAssociations(
            completionsInController("\$this->getTableLocator()->get('Reviews')->find()->contain(['<caret>' => ['fields' => ['id']]]);", name = "Article")
        )
    }

    fun `test array under a key offers the associations of the key`() {
        val result = completionsInController("\$this->getTableLocator()->get('Reviews')->find()->contain(['Authors' => ['<caret>']]);", name = "Article")
        assertSameElements(result, "Profiles", "Reviews")
    }

    fun `test key of an array under a key offers the associations of the key`() {
        val result = completionsInController("\$this->getTableLocator()->get('Reviews')->find()->contain(['Authors' => ['<caret>' => []]]);", name = "Article")
        assertSameElements(result, "Profiles", "Reviews")
    }

    fun `test deeper nesting and dotted keys walk every segment`() {
        val result = completionsInController(
            "\$this->getTableLocator()->get('Reviews')->find()->contain(['Authors.Reviews' => ['Authors' => ['<caret>']]]);",
            name = "Article",
        )
        assertSameElements(result, "Profiles", "Reviews")
    }

    fun `test option values under a key offer nothing`() {
        assertNoCompletionsInController(
            "\$this->getTableLocator()->get('Reviews')->find()->contain(['Authors' => ['fields' => ['<caret>']]]);",
            name = "Article",
        )
    }

    fun `test second argument offers nothing`() {
        val result = completionsInController("\$this->getTableLocator()->get('Reviews')->find()->contain('Authors', '<caret>');", name = "Article")
        assertFalse(result.contains("Movies"))
    }

    fun `test query typed only as Query keeps the all tables list`() {
        myFixture.configureByFilePathAndText("cake3/src/Model/Table/ArticlesTable.php", """
        <?php
        namespace App\Model\Table;

        use Cake\ORM\Query;
        use Cake\ORM\Table;

        class ArticlesTable extends Table
        {
            public function findTopRated(Query ${'$'}query): Query
            {
                return ${'$'}query->matching('<caret>');
            }
        }
        """.trimIndent())
        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings.orEmpty()
        assertTrue(result.contains("Users"))
        assertTrue(result.contains("Movies"))
    }
}
