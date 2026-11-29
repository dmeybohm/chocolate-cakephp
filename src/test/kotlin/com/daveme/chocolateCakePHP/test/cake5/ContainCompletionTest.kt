package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.test.configureByFilePathAndText
import com.intellij.codeInsight.lookup.LookupElementPresentation

class ContainCompletionTest : Cake5BaseTestCase() {

    override val controllerParent = "\\Cake\\Controller\\Controller"

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake5/src5/Controller/ArticleController.php",
            "cake5/src5/Model/Table/ArticlesTable.php",
            "cake5/src5/Model/Table/AuthorsTable.php",
            "cake5/src5/Model/Table/CommentsTable.php",
            "cake5/src5/Model/Table/MoviesTable.php",
            "cake5/src5/Model/Table/RatingsTable.php",
            "cake5/src5/Model/Table/ReviewsTable.php",
            "cake5/src5/Model/Table/UsersTable.php",
            "cake5/vendor/test/test_plugin/src/Model/Table/PluginItemsTable.php",
            "cake5/vendor/test/test_plugin/src/Model/Table/RatingsTable.php"
        )
    }

    fun `test completing table names in contain string parameter`() {
        val result = completionsInController(name = "Article", body = """
            ${'$'}articles = ${'$'}this->fetchTable('Articles');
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
            ${'$'}articles = ${'$'}this->fetchTable('Articles');
            ${'$'}query = ${'$'}articles->find();
            ${'$'}query->contain(['<caret>']);
        """.trimIndent())
        assertTrue(result.contains("Articles"))
        assertTrue(result.contains("Authors"))
        assertTrue(result.contains("Comments"))
    }

    fun `test completing second element in array`() {
        val result = completionsInController(name = "Article", body = """
            ${'$'}articles = ${'$'}this->fetchTable('Articles');
            ${'$'}query = ${'$'}articles->find();
            ${'$'}query->contain(['Authors', '<caret>']);
        """.trimIndent())
        assertTrue(result.contains("Articles"))
        assertTrue(result.contains("Comments"))
    }

    fun `test contain completion from query find method`() {
        val result = completionsInController(name = "Article", body = """
            ${'$'}articles = ${'$'}this->fetchTable('Articles');
            ${'$'}articles->find()->contain('<caret>');
        """.trimIndent())
        assertTrue(result.contains("Authors"))
        assertTrue(result.contains("Comments"))
    }

    fun `test contain completion works on table object directly`() {
        val result = completionsInController(name = "Article", body = """
            ${'$'}articles = ${'$'}this->fetchTable('Articles');
            ${'$'}articles->contain('<caret>');
        """.trimIndent())
        assertTrue(result.contains("Authors"))
        assertTrue(result.contains("Comments"))
    }

    fun `test completing plugin table names in contain`() {
        val result = completionsInController(name = "Article", body = """
            ${'$'}articles = ${'$'}this->fetchTable('Articles');
            ${'$'}query = ${'$'}articles->find();
            ${'$'}query->contain('<caret>');
        """.trimIndent())
        assertTrue(result.contains("PluginItems"))
    }

    fun `test cakephp 2 plugin does not widen contain completion`() {
        myFixture.addFileToProject("cake5/lib/Stray/StrayTable.php", """
        <?php
        namespace Vendor\Stray\Model\Table;

        class StrayTable extends \Cake\ORM\Table {}
        """.trimIndent())
        updateSettings {
            pluginConfigs = pluginConfigs +
                CakeTwoPluginConfig(pluginName = "DebugKit", pluginPath = "app/Plugin/DebugKit")
        }

        val result = completionsInController(name = "Article", body = """
            ${'$'}articles = ${'$'}this->fetchTable('Articles');
            ${'$'}articles->find()->contain('<caret>');
        """.trimIndent())
        assertTrue(result.contains("Articles"))
        assertFalse(result.contains("Stray"))
    }

    fun `test contain completion in custom finder method`() {
        myFixture.configureByFilePathAndText("cake5/src5/Model/Table/ArticlesTable.php", """
        <?php
        namespace App\Model\Table;

        use Cake\ORM\Query\SelectQuery;
        use Cake\ORM\Table;

        class ArticlesTable extends Table
        {
            public function findTopRated(SelectQuery ${'$'}query): SelectQuery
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
        val result = completionsInController("\$this->fetchTable('Reviews')->find()->contain('<caret>');", name = "Article")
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
            completionsInController("\$this->fetchTable('Reviews')->find()->matching('Authors')->contain('<caret>');", name = "Article")
        )
    }

    fun `test each association path method offers the aliases`() {
        for (method in listOf("matching", "notMatching", "innerJoinWith", "leftJoinWith")) {
            assertOffersOnlyReviewsAssociations(
                completionsInController("\$this->fetchTable('Reviews')->find()->$method('<caret>');", name = "Article")
            )
        }
    }

    fun `test dotted path offers the associations of the hop`() {
        val result = completionsInController("\$this->fetchTable('Reviews')->find()->contain('Authors.<caret>');", name = "Article")
        assertSameElements(result, "Profiles", "Reviews")
    }

    fun `test dotted path matches and inserts only the last segment`() {
        insertedCompletionInController("\$this->fetchTable('Reviews')->find()->contain('Authors.Pro<caret>');", name = "Article")
        myFixture.checkResult("""
        <?php
        namespace App\Controller;

        class ArticleController extends \Cake\Controller\Controller
        {
            public function index()
            {
                ${'$'}this->fetchTable('Reviews')->find()->contain('Authors.Profiles');
            }
        }

        """.trimIndent())
    }

    fun `test dotted path through an unconfigured table offers the convention list`() {
        val result = completionsInController("\$this->fetchTable('Reviews')->find()->contain('Comments.<caret>');", name = "Article")
        assertTrue(result.contains("Articles"))
        assertTrue(result.contains("Users"))
    }

    fun `test dotted path through an unknown association offers nothing`() {
        assertNoCompletionsInController("\$this->fetchTable('Reviews')->find()->contain('Missing.<caret>');", name = "Article")
    }

    fun `test dotted path through an undeclared association offers nothing`() {
        assertNoCompletionsInController("\$this->fetchTable('Reviews')->find()->contain('Articles.<caret>');", name = "Article")
    }

    fun `test array key offers the aliases`() {
        assertOffersOnlyReviewsAssociations(
            completionsInController("\$this->fetchTable('Reviews')->find()->contain(['<caret>' => ['fields' => ['id']]]);", name = "Article")
        )
    }

    fun `test array under a key offers the associations of the key`() {
        val result = completionsInController("\$this->fetchTable('Reviews')->find()->contain(['Authors' => ['<caret>']]);", name = "Article")
        assertSameElements(result, "Profiles", "Reviews")
    }

    fun `test key of an array under a key offers the associations of the key`() {
        val result = completionsInController("\$this->fetchTable('Reviews')->find()->contain(['Authors' => ['<caret>' => []]]);", name = "Article")
        assertSameElements(result, "Profiles", "Reviews")
    }

    fun `test deeper nesting and dotted keys walk every segment`() {
        val result = completionsInController(
            "\$this->fetchTable('Reviews')->find()->contain(['Authors.Reviews' => ['Authors' => ['<caret>']]]);",
            name = "Article",
        )
        assertSameElements(result, "Profiles", "Reviews")
    }

    fun `test option values under a key offer nothing`() {
        assertNoCompletionsInController(
            "\$this->fetchTable('Reviews')->find()->contain(['Authors' => ['fields' => ['<caret>']]]);",
            name = "Article",
        )
    }

    fun `test second argument offers nothing`() {
        val result = completionsInController("\$this->fetchTable('Reviews')->find()->contain('Authors', '<caret>');", name = "Article")
        assertFalse(result.contains("Movies"))
    }

    fun `test query typed only as SelectQuery keeps the all tables list`() {
        myFixture.configureByFilePathAndText("cake5/src5/Model/Table/ArticlesTable.php", """
        <?php
        namespace App\Model\Table;

        use Cake\ORM\Query\SelectQuery;
        use Cake\ORM\Table;

        class ArticlesTable extends Table
        {
            public function findTopRated(SelectQuery ${'$'}query): SelectQuery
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
