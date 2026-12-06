package com.daveme.chocolateCakePHP.test.cake5

class AssociatedTableTest : Cake5BaseTestCase() {

    override val controllerParent = "Controller"

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake5/src5/Controller/AppController.php",
            "cake5/src5/Model/Table/MoviesTable.php",
            "cake5/src5/Model/Table/ArticlesTable.php"
        )
    }

    fun `test associated table methods are completed`() {
        configure(controller(
            action = "ownedBy", uses = listOf("Cake\\Controller\\Controller"),
            body = """
                ${'$'}moviesTable = ${'$'}this->fetchTable('Movies');
                ${'$'}moviesTable->Articles-><caret>
                """.trimIndent(),
        ))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertNotEmpty(result)
        assertTrue(result!!.contains("myCustomArticleMethod"))
    }

    fun `test associated table methods are completed 2`() {
        configure(controller(
            action = "ownedBy", uses = listOf("Cake\\Controller\\Controller"),
            body = """${'$'}this->Movies->Articles-><caret>""",
        ))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertNotEmpty(result)
        assertTrue(result!!.contains("myCustomArticleMethod"))
    }

    fun `test associated tables themselves are completed`() {
        configure(controller(
            action = "ownedBy", uses = listOf("Cake\\Controller\\Controller"),
            body = """${'$'}this-><caret>""",
        ))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertNotEmpty(result)
        assertTrue(result!!.contains("Articles"))
    }

    fun `test nested associated tables themselves are completed`() {
        configure(controller(
            action = "ownedBy", uses = listOf("Cake\\Controller\\Controller"),
            body = """${'$'}this->Movies-><caret>""",
        ))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertNotEmpty(result)
        assertTrue(result!!.contains("Articles"))
    }

    fun `test custom finders on associated tables are completed`() {
        configure(controller(
            action = "ownedBy", uses = listOf("Cake\\Controller\\Controller"),
            body = """${'$'}this->Movies->Articles->Movies->find('<caret>""",
        ))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertNotEmpty(result)
        assertTrue(result!!.contains("ownedBy"))
    }

    fun `test custom finders on associated tables are completed with table locators`() {
        configure(controller(
            action = "ownedBy", uses = listOf("Cake\\Controller\\Controller"),
            body = """
                ${'$'}articles = ${'$'}this->fetchTable('Articles');
                ${'$'}articles->Movies->find('<caret>
                """.trimIndent(),
        ))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertNotEmpty(result)
        assertTrue(result!!.contains("ownedBy"))
    }
}