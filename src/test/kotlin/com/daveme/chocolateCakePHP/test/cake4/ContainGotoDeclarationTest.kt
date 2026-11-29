package com.daveme.chocolateCakePHP.test.cake4

import com.daveme.chocolateCakePHP.model.ContainGotoDeclarationHandler
import com.daveme.chocolateCakePHP.test.configureByFilePathAndText

class ContainGotoDeclarationTest : Cake4BaseTestCase() {

    override val controllerParent = "\\Cake\\Controller\\Controller"

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake4/src4/Controller/ArticleController.php",
            "cake4/src4/Model/Table/ArticlesTable.php",
            "cake4/src4/Model/Table/AuthorsTable.php",
            "cake4/src4/Model/Table/CommentsTable.php",
            "cake4/src4/Model/Table/MoviesTable.php",
            "cake4/src4/Model/Table/ProfilesTable.php",
            "cake4/src4/Model/Table/ReviewsTable.php",
            "cake4/src4/Model/Table/UsersTable.php",
            "cake4/vendor/test/test_plugin/src/Model/Table/PluginItemsTable.php",
            "cake4/vendor/test/test_plugin/src/Model/Table/RatingsTable.php"
        )
    }

    fun `test can navigate to table from contain string parameter`() {
        configure(controller("Article", body = """
            ${'$'}articles = ${'$'}this->fetchTable('Articles');
            ${'$'}query = ${'$'}articles->find();
            ${'$'}query->contain('<caret>Authors');
        """.trimIndent()))

        assertGoesToFilename<ContainGotoDeclarationHandler>("AuthorsTable.php")
    }

    fun `test can navigate to table from contain array parameter`() {
        configure(controller("Article", body = """
            ${'$'}articles = ${'$'}this->fetchTable('Articles');
            ${'$'}query = ${'$'}articles->find();
            ${'$'}query->contain(['<caret>Comments']);
        """.trimIndent()))

        assertGoesToFilename<ContainGotoDeclarationHandler>("CommentsTable.php")
    }

    fun `test can navigate from second element in array`() {
        configure(controller("Article", body = """
            ${'$'}articles = ${'$'}this->fetchTable('Articles');
            ${'$'}query = ${'$'}articles->find();
            ${'$'}query->contain(['Authors', '<caret>Comments']);
        """.trimIndent()))

        assertGoesToFilename<ContainGotoDeclarationHandler>("CommentsTable.php")
    }

    fun `test does not navigate on empty string`() {
        configure(controller("Article", body = """
            ${'$'}articles = ${'$'}this->fetchTable('Articles');
            ${'$'}query = ${'$'}articles->find();
            ${'$'}query->contain('<caret>');
        """.trimIndent()))

        assertNoGotoTargets<ContainGotoDeclarationHandler>()
    }

    fun `test navigates to first part of nested association`() {
        configure(controller("Article", body = """
            ${'$'}articles = ${'$'}this->fetchTable('Articles');
            ${'$'}query = ${'$'}articles->find();
            ${'$'}query->contain('<caret>Authors.Addresses');
        """.trimIndent()))

        assertGoesToFilename<ContainGotoDeclarationHandler>("AuthorsTable.php")
    }

    fun `test navigation works from query find method`() {
        configure(controller("Article", body = """
            ${'$'}articles = ${'$'}this->fetchTable('Articles');
            ${'$'}articles->find()->contain('<caret>Movies');
        """.trimIndent()))

        assertGoesToFilename<ContainGotoDeclarationHandler>("MoviesTable.php")
    }

    fun `test navigation works on table object directly`() {
        configure(controller("Article", body = """
            ${'$'}articles = ${'$'}this->fetchTable('Articles');
            ${'$'}articles->contain('<caret>Authors');
        """.trimIndent()))

        assertGoesToFilename<ContainGotoDeclarationHandler>("AuthorsTable.php")
    }

    fun `test navigation works in custom finder method`() {
        myFixture.configureByFilePathAndText("cake4/src4/Model/Table/ArticlesTable.php", """
        <?php
        namespace App\Model\Table;

        use Cake\ORM\Query;
        use Cake\ORM\Table;

        class ArticlesTable extends Table
        {
            public function findTopRated(Query ${'$'}query): Query
            {
                return ${'$'}query->contain('<caret>Authors');
            }
        }
        """.trimIndent())

        assertGoesToFilename<ContainGotoDeclarationHandler>("AuthorsTable.php")
    }

    fun `test can navigate to plugin table from contain`() {
        configure(controller("Article", body = """
            ${'$'}articles = ${'$'}this->fetchTable('Articles');
            ${'$'}query = ${'$'}articles->find();
            ${'$'}query->contain('<caret>PluginItems');
        """.trimIndent()))

        assertGoesToFilename<ContainGotoDeclarationHandler>("PluginItemsTable.php")
    }

    fun `test navigation works in custom finder method with array`() {
        myFixture.configureByFilePathAndText("cake4/src4/Model/Table/ArticlesTable.php", """
        <?php
        namespace App\Model\Table;

        use Cake\ORM\Query;
        use Cake\ORM\Table;

        class ArticlesTable extends Table
        {
            public function findTopRated(Query ${'$'}query): Query
            {
                return ${'$'}query->contain(['<caret>Comments', 'Authors']);
            }
        }
        """.trimIndent())

        assertGoesToFilename<ContainGotoDeclarationHandler>("CommentsTable.php")
    }

    private fun assertReviewsQueryGoesTo(call: String, filename: String) {
        configure(controller("Article", body = "\$this->fetchTable('Reviews')->find()->$call;"))
        assertGoesToFilename<ContainGotoDeclarationHandler>(filename)
    }

    private fun assertReviewsQueryGoesNowhere(call: String) {
        configure(controller("Article", body = "\$this->fetchTable('Reviews')->find()->$call;"))
        assertEmpty(gotoDeclarationHandlerTargets(ContainGotoDeclarationHandler()).orEmpty().toList())
    }

    fun `test undeclared association on a configured table navigates nowhere`() {
        assertReviewsQueryGoesNowhere("contain('<caret>Articles')")
    }

    fun `test segment after an undeclared association navigates nowhere`() {
        assertReviewsQueryGoesNowhere("contain('Articles.<caret>Authors')")
    }

    fun `test alias navigates to the table it resolves to`() {
        assertReviewsQueryGoesTo("contain('<caret>Authors')", "UsersTable.php")
    }

    fun `test addAssociations alias navigates to the table it resolves to`() {
        assertReviewsQueryGoesTo("contain('<caret>Editors')", "UsersTable.php")
    }

    fun `test plugin alias navigates to the plugin table`() {
        assertReviewsQueryGoesTo("contain('<caret>Ratings')", "RatingsTable.php")
    }

    fun `test caret in the first segment navigates to the first hop`() {
        assertReviewsQueryGoesTo("contain('Auth<caret>ors.Profiles')", "UsersTable.php")
    }

    fun `test caret in the second segment navigates by the second hop`() {
        assertReviewsQueryGoesTo("contain('Authors.Prof<caret>iles')", "ProfilesTable.php")
    }

    fun `test caret at the start of the second segment navigates by the second hop`() {
        assertReviewsQueryGoesTo("contain('Authors.<caret>Profiles')", "ProfilesTable.php")
    }

    fun `test matching navigates like contain`() {
        assertReviewsQueryGoesTo("matching('<caret>Authors')", "UsersTable.php")
    }

    fun `test array key navigates to the table it resolves to`() {
        assertReviewsQueryGoesTo("contain(['<caret>Authors' => ['Profiles']])", "UsersTable.php")
    }

    fun `test array under a key navigates by the key`() {
        assertReviewsQueryGoesTo("contain(['Authors' => ['<caret>Profiles']])", "ProfilesTable.php")
    }

    fun `test dotted segment under a key navigates by the key`() {
        assertReviewsQueryGoesTo("contain(['Authors' => ['Reviews.<caret>Editors']])", "UsersTable.php")
    }
}
