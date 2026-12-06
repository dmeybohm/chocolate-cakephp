package com.daveme.chocolateCakePHP.test.cake6

import com.daveme.chocolateCakePHP.model.TableLocatorGotoDeclarationHandler

class CellFetchTableTest : Cake6BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake6/src6/Controller/AppController.php",
            "cake6/src6/Model/Table/ArticlesTable.php",
            "cake6/src6/Model/Table/MoviesTable.php",
            "cake6/src6/Model/Entity/Article.php",
            "cake6/src6/Model/Entity/Movie.php"
        )
    }

    private fun cellWithBody(body: String) {
        configure(writeFile("cake6/src6/View/Cell/InventoryCell.php", """
        <?php
        namespace App\View\Cell;

        use Cake\View\Cell;

        class InventoryCell extends Cell
        {
            public function display(${'$'}id) {
                $body
            }
        }
        """.trimIndent()))
    }

    fun `test fetchTable in a cell returns the table class`() {
        cellWithBody("\$this->fetchTable('Articles')-><caret>")
        val result = completions()
        assertContainsElements(result, "myCustomArticleMethod")
    }

    fun `test fetchTable argument in a cell is completed`() {
        cellWithBody("\$this->fetchTable('<caret>')")
        val result = completions()
        assertContainsElements(result, "Articles", "Movies")
    }

    fun `test get through fetchTable in a cell returns the entity`() {
        cellWithBody("""
            ${'$'}articles = ${'$'}this->fetchTable('Articles');
            ${'$'}article = ${'$'}articles->get(${'$'}id);
            ${'$'}article-><caret>
        """.trimIndent())
        val result = completions()
        assertContainsElements(result, "someArticleMethod")
    }

    fun `test goto declaration from fetchTable in a cell`() {
        cellWithBody("\$this->fetchTable('<caret>Movies');")
        assertGoesToTableClass<TableLocatorGotoDeclarationHandler>("MoviesTable")
    }

}
