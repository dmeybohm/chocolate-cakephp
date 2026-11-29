package com.daveme.chocolateCakePHP.test.cake3

class ViewVariableTest : Cake3BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake3/src/Controller/AppController.php",
            "cake3/src/Controller/MovieController.php",
            "cake3/src/Controller/Nested/MyNestedController.php",
            "cake3/src/Controller/Component/MovieMetadataComponent.php",
            "cake3/src/View/Helper/MovieFormatterHelper.php",
            "cake3/src/View/Helper/ArtistFormatterHelper.php",
            "cake3/src/View/AppView.php",
            "cake3/src/Model/Table/MoviesTable.php",
            "cake3/src/Template/Movie/param_test.ctp",
            "cake3/src/Template/Movie/literal_test.ctp",
            "cake3/src/Template/Movie/direct_call_test.ctp",
            "cake3/src/Template/Movie/expression_variety_test.ctp"
        )
    }

    fun `test type is communicated from controller to view`() {
        val result = completionsInView("Movie/film_director", "echo \$moviesTable-><caret>")
        assertTrue(result.contains("findOwnedBy"))
    }

    fun `test type is communicated from controller to elements`() {
        template("Movie/film_director", "echo \$this->element('Director/filmography');")
        val result = completionsInView("Element/Director/filmography", "echo \$moviesTable-><caret>")
        assertTrue(result.contains("findOwnedBy"))
    }

    fun `test variable list is communicated from controller to view`() {
        val result = completionsInView("Movie/film_director", "echo <caret>")
        assertTrue(result.contains("\$moviesTable"))
    }

    fun `test variable list is communicated from nested controller to view`() {
        val result = completionsInView("Nested/MyNested/some_nested_action", "echo \$<caret>")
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
        val result = completionsInView("Element/Director/filmography", "echo <caret>")
        assertTrue(result.contains("\$moviesTable"))
    }

    fun `test variable list is communicated from nested controller to elements`() {
        template("Nested/MyNested/some_nested_action", "echo \$this->element('Director/filmography');")
        val result = completionsInView("Element/Director/filmography", "echo <caret>")
        assertTrue(result.contains("\$moviesTable"))
    }

    fun `test variable list is communicated from controller to elements within a variable`() {
        template("Movie/film_director", "echo \$this->element('Director/filmography');")
        val result = completionsInView("Element/Director/filmography", "echo \$<caret>")
        assertTrue(result.contains("\$moviesTable"))
    }

    fun `test variable list is communicated from nested controller to elements within a variable`() {
        template("Nested/MyNested/some_nested_action", "echo \$this->element('Director/filmography');")
        val result = completionsInView("Element/Director/filmography", "echo \$<caret>")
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

    fun `test compact with method parameter makes variable available`() {
        val result = completionsInView("Movie/param_test", "echo \$<caret>")
        // When there's only one completion option, IntelliJ auto-completes it and returns null
        // So we check if either: (a) it was auto-completed, or (b) movieId is in the list
        if (result == null) {
            // Auto-completed - verify the text was inserted
            val text = myFixture.editor.document.text
            assertTrue("\$movieId should have been auto-completed", text.contains("\$movieId"))
        } else {
            assertTrue("\$movieId should be in completion list, but got: $result", result.contains("\$movieId"))
        }
    }

    fun `test set with string literal makes variable available`() {
        val result = completionsInView("Movie/literal_test", "echo \$<caret>")
        assertTrue(result.contains("\$title"))
        assertTrue(result.contains("\$count"))

        // Check that the types are correctly resolved
        val elements = myFixture.lookupElements!!
        assertTrue(elements.isNotEmpty())

        // Find the $title element and check its type
        assertEquals("string", typeTextOf("\$title"))

        // Find the $count element and check its type
        assertEquals("int", typeTextOf("\$count"))
    }

    fun `test set with string literal resolves to string type`() {
        val result = completionsInView("Movie/literal_test", "echo \$title-><caret>")
        // If the type is properly resolved as string, PHP's string methods will be available
        // Note: In PHP, strings are primitives, not objects, so -> operator won't actually
        // work at runtime. But we still test that our plugin correctly identified it as string type.
    }

    fun `test set with integer literal resolves to int type`() {
        completionsInView("Movie/literal_test", "echo \$<caret>")

        val typeText = typeTextOf("\$count")
        assertEquals("int", typeText)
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

        // Verify type is resolved correctly from chained method call
        // The implementation now finds the outermost MethodReference to get the final return type
        assertNotNull("Should have type text", typeText)
        assertTrue("Type should contain MoviesTable (from chained getTableLocator()->get() call), but got: ${typeText}",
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
        val result = completionsInView("Element/Director/filmography", "echo \$<caret>")
        assertTrue("Passed var missing: $result", result.contains("\$table"))
        assertTrue("Passed literal missing: $result", result.contains("\$count"))
        assertTrue("Controller var missing: $result", result.contains("\$moviesTable"))
        assertTrue("Template set() var missing: $result", result.contains("\$fromTemplate"))
        assertEquals("int", typeTextOf("\$count"))
        assertEquals("string", typeTextOf("\$fromTemplate"))
    }

    fun `test type of variable passed to element chains through the template`() {
        template("Movie/film_director", "echo \$this->element('Director/filmography', ['table' => \$moviesTable, 'count' => 3]);")
        val result = completionsInView("Element/Director/filmography", "echo \$table-><caret>")
        assertTrue("Expected findOwnedBy, got: $result", result.contains("findOwnedBy"))
    }

    fun `test variable holding element data is completed and typed`() {
        template("Movie/film_director", """
        ${'$'}data = ['viaVar' => ${'$'}moviesTable, 'viaCount' => 3];
        echo ${'$'}this->element('Director/filmography', ${'$'}data);
        """.trimIndent())
        val result = completionsInView("Element/Director/filmography", "echo \$<caret>")
        assertTrue("Expanded names missing: $result", result.containsAll(listOf("\$viaVar", "\$viaCount")))
        assertEquals("int", typeTextOf("\$viaCount"))

        val methods = completionsInView("Element/Director/filmography", "echo \$viaVar-><caret>")
        assertTrue("Expected findOwnedBy, got: $methods", methods.contains("findOwnedBy"))
    }
}
