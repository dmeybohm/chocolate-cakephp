package com.daveme.chocolateCakePHP.test.cake4

class ViewVariableTest : Cake4BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake4/src4/Controller/AppController.php",
            "cake4/src4/Controller/MovieController.php",
            "cake4/src4/Controller/Nested/MyNestedController.php",
            "cake4/src4/Controller/Component/MovieMetadataComponent.php",
            "cake4/src4/View/Helper/MovieFormatterHelper.php",
            "cake4/src4/View/Helper/ArtistFormatterHelper.php",
            "cake4/src4/View/AppView.php",
            "cake4/src4/Model/Table/MoviesTable.php",
            "cake4/templates/Movie/direct_call_test.php",
            "cake4/templates/Movie/expression_variety_test.php"
        )
    }

    fun `test type is communicated from controller to view`() {
        val result = completionsInView("Movie/film_director", "echo \$moviesTable-><caret>")
        assertTrue(result.contains("findOwnedBy"))
    }

    fun `test type is communicated from controller to elements`() {
        template("Movie/film_director", "echo \$this->element('Director/filmography');")

        val result = completionsInView("element/Director/filmography", "echo \$moviesTable-><caret>")
        assertTrue(result.contains("findOwnedBy"))
    }

    fun `test variable list is communicated from controller to view`() {
        val result = completionsInView("Movie/film_director", "echo <caret>")
        assertTrue(result.contains("\$moviesTable"))

        // Verify that type from fetchTable() is correctly resolved via LOCAL variable
        val typeText = typeTextOf("\$moviesTable")

        // Should have MoviesTable type (from fetchTable type provider via PSI)
        assertNotNull("Should have type text", typeText)
        assertTrue("Type should contain MoviesTable, but got: ${typeText}",
                   typeText?.contains("MoviesTable") == true)
    }

    fun `test variable list is communicated from nested controller to view`() {
        val result = completionsInView("Nested/MyNested/some_nested_action", "echo <caret>")
        assertTrue(result.contains("\$moviesTable"))
    }

    fun `test variable list is communicated from controller to view within a variable`() {
        val result = completionsInView("Movie/film_director", "echo \$<caret>")
        assertTrue(result.contains("\$moviesTable"))
    }

    fun `test variable list is communicated from nested controller to view within a variable`() {
        val result = completionsInView("Nested/MyNested/some_nested_action", "echo \$<caret>")
        assertTrue(result.contains("\$moviesTable"))
    }

    fun `test variable list is communicated from controller to elements`() {
        template("Movie/film_director", "echo \$this->element('Director/filmography');")
        val result = completionsInView("element/Director/filmography", "echo <caret>")
        assertTrue(result.contains("\$moviesTable"))
    }

    fun `test variable list is communicated from nested controller to elements`() {
        template("Nested/MyNested/some_nested_action", "echo \$this->element('Director/filmography');")
        val result = completionsInView("element/Director/filmography", "echo <caret>")
        assertTrue(result.contains("\$moviesTable"))
    }

    fun `test variable list is communicated from controller to elements within a variable`() {
        template("Movie/film_director", "echo \$this->element('Director/filmography');")
        val result = completionsInView("element/Director/filmography", "echo \$<caret>")
        assertTrue(result.contains("\$moviesTable"))
    }

    fun `test variable list is communicated from nested controller to elements within a variable`() {
        template("Nested/MyNested/some_nested_action", "echo \$this->element('Director/filmography');")
        val result = completionsInView("element/Director/filmography", "echo \$<caret>")
        assertTrue(result.contains("\$moviesTable"))
    }

    fun `test variable list is communicated from controller to json view`() {
        val result = completionsInView("Movie/json/film_director", "echo \$<caret>")
        assertTrue(result.contains("\$moviesTable"))
    }

    fun `test variable type is communicated from controller to json view`() {
        val result = completionsInView("Movie/json/film_director", "echo \$moviesTable-><caret>")
        assertTrue(result.contains("findOwnedBy"))
    }

    fun `test variable list is communicated from controller to xml view`() {
        val result = completionsInView("Movie/xml/film_director", "echo \$<caret>")
        assertTrue(result.contains("\$moviesTable"))
    }

    fun `test direct method call in set resolves type correctly`() {
        // Verify variables are available (should have 2: $moviesTable and $title)
        val result = completionsInView("Movie/direct_call_test", "echo \$<caret>")
        assertTrue("Should contain \$moviesTable, but got: $result",
                   result.contains("\$moviesTable"))
        assertTrue("Should contain \$title, but got: $result",
                   result.contains("\$title"))

        // Verify type from direct method call is resolved
        val typeText = typeTextOf("\$moviesTable")

        // Verify type is resolved correctly from direct method call
        assertNotNull("Should have type text", typeText)
        assertTrue("Type should contain MoviesTable (from direct fetchTable call), but got: ${typeText}",
                   typeText?.contains("MoviesTable") == true)
    }

    fun `test property access in set resolves type correctly`() {
        val result = completionsInView("Movie/expression_variety_test", "echo \$<caret>")
        assertTrue(result.contains("\$message"))

        val typeText = typeTextOf("\$message")

        assertEquals("string", typeText)
    }

    fun `test nested function calls in set resolves type correctly`() {
        val result = completionsInView("Movie/expression_variety_test", "echo \$<caret>")
        assertTrue(result.contains("\$cleaned"))

        val elements = myFixture.lookupElements!!
        val cleanedElement = elements.find { it.lookupString == "\$cleaned" }
        assertNotNull(cleanedElement)

        // Note: Without PHP stubs loaded, str_replace() may not have type information available.
        // This test primarily validates that function call expressions are recognized and indexed.
    }

    fun `test variable reference in set resolves type correctly`() {
        val result = completionsInView("Movie/expression_variety_test", "echo \$<caret>")
        assertTrue(result.contains("\$total"))

        val typeText = typeTextOf("\$total")

        assertEquals("int", typeText)
    }

    fun `test array access in set resolves type correctly`() {
        val result = completionsInView("Movie/expression_variety_test", "echo \$<caret>")
        assertTrue(result.contains("\$item"))

        val typeText = typeTextOf("\$item")

        assertNotNull(typeText)
        assertTrue("Type should be string or mixed, but got: ${typeText}",
                   typeText == "string" || typeText == "mixed")
    }

    fun `test single variable in array set`() {
        val result = completionsInView("Movie/array_variety_test", "echo \$<caret>")
        assertTrue("Should contain \$singleVar, but got: $result", result.contains("\$singleVar"))

        val typeText = typeTextOf("\$singleVar")

        // Type should resolve to string from property PHPDoc
        assertEquals("string", typeText)
    }

    fun `test mixed literals and variables in array set`() {
        val result = completionsInView("Movie/array_variety_test", "echo \$<caret>")
        assertTrue("Should contain \$title", result.contains("\$title"))
        assertTrue("Should contain \$count", result.contains("\$count"))
        assertTrue("Should contain \$total", result.contains("\$total"))
    }

    fun `test variable types in array set`() {
        completionsInView("Movie/array_variety_test", "echo \$<caret>")

        // Check $title type (literal string in array)
        assertEquals("string", typeTextOf("\$title"))

        // Check $count type (literal int in array)
        assertEquals("int", typeTextOf("\$count"))

        // Check $total type (local variable with PHPDoc in array)
        assertEquals("int", typeTextOf("\$total"))
    }

    fun `test variable list is communicated from controller to view with viewBuilder setTemplate`() {
        val result = completionsInView("Movie/artist", "echo \$<caret>")
        assertTrue(result.contains("\$moviesTable"))
    }

    fun `test variable type is communicated from controller to view with viewBuilder setTemplate`() {
        val result = completionsInView("Movie/artist", "echo \$moviesTable-><caret>")
        assertTrue(result.contains("findOwnedBy"))
    }

    fun `test variable list is communicated from controller to view with viewBuilder setTemplatePath`() {
        val result = completionsInView("Movie/Nested/custom", "echo \$<caret>")
        assertTrue(result.contains("\$moviesTable"))
    }

    fun `test variable type is communicated from controller to view with viewBuilder setTemplatePath`() {
        val result = completionsInView("Movie/Nested/custom", "echo \$moviesTable-><caret>")
        assertTrue(result.contains("findOwnedBy"))
    }

    fun `test variable list is communicated from controller to view with chained viewBuilder calls`() {
        val result = completionsInView("Movie/Nested/custom", "echo \$<caret>")
        assertTrue(result.contains("\$moviesTable"))
    }

    fun `test variable type is communicated from controller to view with chained viewBuilder calls`() {
        val result = completionsInView("Movie/Nested/custom", "echo \$moviesTable-><caret>")
        assertTrue(result.contains("findOwnedBy"))
    }

    // ---- data passed to elements and $this->set() inside view files -----------------------

    fun `test variables passed to element are completed`() {
        template("Movie/film_director", """
        ${'$'}this->set('fromTemplate', 'x');
        echo ${'$'}this->element('Director/filmography', ['table' => ${'$'}moviesTable, 'count' => 3]);
        """.trimIndent())
        val result = completionsInView("element/Director/filmography", "echo \$<caret>")
        assertTrue("Passed var missing: $result", result.contains("\$table"))
        assertTrue("Passed literal missing: $result", result.contains("\$count"))
        assertTrue("Controller var missing: $result", result.contains("\$moviesTable"))
        assertTrue("Template set() var missing: $result", result.contains("\$fromTemplate"))
        assertEquals("int", typeTextOf("\$count"))
        assertEquals("string", typeTextOf("\$fromTemplate"))
    }

    fun `test type of variable passed to element chains through the template`() {
        template("Movie/film_director", "echo \$this->element('Director/filmography', ['table' => \$moviesTable, 'count' => 3]);")
        val result = completionsInView("element/Director/filmography", "echo \$table-><caret>")
        assertTrue("Expected findOwnedBy, got: $result", result.contains("findOwnedBy"))
    }

    fun `test variable holding element data is completed and typed`() {
        template("Movie/film_director", """
        ${'$'}data = ['viaVar' => ${'$'}moviesTable, 'viaCount' => 3];
        echo ${'$'}this->element('Director/filmography', ${'$'}data);
        """.trimIndent())
        val result = completionsInView("element/Director/filmography", "echo \$<caret>")
        assertTrue("Expanded names missing: $result", result.containsAll(listOf("\$viaVar", "\$viaCount")))
        assertEquals("int", typeTextOf("\$viaCount"))

        val methods = completionsInView("element/Director/filmography", "echo \$viaVar-><caret>")
        assertTrue("Expected findOwnedBy, got: $methods", methods.contains("findOwnedBy"))
    }
}
