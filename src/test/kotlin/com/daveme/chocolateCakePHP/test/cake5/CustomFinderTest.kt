package com.daveme.chocolateCakePHP.test.cake5

class CustomFinderTest : Cake5BaseTestCase() {

    override val controllerParent = "Controller"

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake5/src5/Controller/AppController.php",
            "cake5/src5/Model/Table/MoviesTable.php"
        )
    }

    fun `test custom finder from Table class is generated when doing a find`() {
        configure(controller(
            action = "ownedBy", uses = listOf("Cake\\Controller\\Controller"),
            body = """
                ${'$'}moviesTable = ${'$'}this->fetchTable('Movies');
                ${'$'}moviesTable->find('<caret>
                """.trimIndent(),
        ))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertNotEmpty(result)
        assertTrue(result!!.contains("ownedBy"))
    }

    fun `test custom finder class is generated when doing a find from a dynamic property`() {
        configure(controller(
            action = "ownedBy", uses = listOf("Cake\\Controller\\Controller"),
            body = """${'$'}this->Movies->find('<caret>""",
        ))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertNotEmpty(result)
        assertTrue(result!!.contains("ownedBy"))
    }

    fun `test custom finder does not generate an empty completion`() {
        configure(controller(
            action = "ownedBy", uses = listOf("Cake\\Controller\\Controller"),
            body = """
                ${'$'}moviesTable = ${'$'}this->fetchTable('Movies');
                ${'$'}moviesTable->find('<caret>
                """.trimIndent(),
        ))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertNotEmpty(result)
        assertFalse(result!!.contains(""))
    }

    fun `test custom finder does not generate two 'all' completions`() {
        configure(controller(
            action = "ownedBy", uses = listOf("Cake\\Controller\\Controller"),
            body = """
                ${'$'}moviesTable = ${'$'}this->fetchTable('Movies');
                ${'$'}moviesTable->find('<caret>
                """.trimIndent(),
        ))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertNotEmpty(result)
        val allInstances = result!!.count({ it.equals("all", ignoreCase=true) })
        assertEquals(1, allInstances)
    }

    fun `test nested custom finder is generated when doing a find`() {
        configure(controller(
            action = "ownedBy", uses = listOf("Cake\\Controller\\Controller"),
            body = """
                ${'$'}moviesTable = ${'$'}this->fetchTable('Movies');
                ${'$'}moviesTable->find('ownedBy')->find('<caret>
                """.trimIndent(),
        ))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertNotEmpty(result)
        assertTrue(result!!.contains("ownedBy"))
    }

    fun `test nested custom finder is generated when doing a find three levels deep`() {
        configure(controller(
            action = "ownedBy", uses = listOf("Cake\\Controller\\Controller"),
            body = """
                ${'$'}moviesTable = ${'$'}this->fetchTable('Movies');
                ${'$'}moviesTable->find('ownedBy')->find('list')->find('<caret>
                """.trimIndent(),
        ))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertNotEmpty(result)
        assertTrue(result!!.contains("ownedBy"))
    }

    fun `test nested custom finder is generated when doing a find three levels deep with intermediate vars`() {
        configure(controller(
            action = "ownedBy", uses = listOf("Cake\\Controller\\Controller"),
            body = """
                ${'$'}moviesTable = ${'$'}this->fetchTable('Movies');
                ${'$'}foo = ${'$'}moviesTable->find('ownedBy')->find('list');
                ${'$'}foo->find('<caret>
                """.trimIndent(),
        ))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertNotEmpty(result)
        assertTrue(result!!.contains("ownedBy"))
    }

    fun `test nested custom finder is generated when doing a find three levels deep with other calls inbetween`() {
        configure(controller(
            action = "ownedBy", uses = listOf("Cake\\Controller\\Controller"),
            body = """
                ${'$'}moviesTable = ${'$'}this->fetchTable('Movies');
                ${'$'}foo = ${'$'}moviesTable->find('ownedBy')->find('list')->where('foo', 'bar');
                ${'$'}foo->find('<caret>
                """.trimIndent(),
        ))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertNotEmpty(result)
        assertTrue(result!!.contains("ownedBy"))
    }

    fun `test nested custom finder does not continue autocompleting for non-query methods`() {
        configure(controller(
            action = "ownedBy", uses = listOf("Cake\\Controller\\Controller"),
            body = """
                ${'$'}moviesTable = ${'$'}this->fetchTable('Movies');
                ${'$'}foo = ${'$'}moviesTable->find('ownedBy')->toArray();
                ${'$'}foo->find('<caret>
                """.trimIndent(),
        ))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertFalse(result!!.contains("ownedBy"))
    }

    fun `test custom finder from custom Table class name is generated when doing a find`() {
        configure(controller(
            action = "ownedBy", uses = listOf("Cake\\Controller\\Controller", "App\\Model\\Table\\MoviesTable"),
            body = """
                ${'$'}myMovies = ${'$'}this->fetchTable('MyMovies', [
                    'className' => MoviesTable::class,
                ]);
                ${'$'}myMovies->find('<caret>
                """.trimIndent(),
        ))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertNotEmpty(result)
        assertTrue(result!!.contains("ownedBy"))
    }
}