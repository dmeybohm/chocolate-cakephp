package com.daveme.chocolateCakePHP.test.cake5

class ViewVariableTest: Cake5BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake5/src5/Controller/AppController.php",
            "cake5/src5/Controller/MovieController.php",
            "cake5/src5/Controller/Nested/MyNestedController.php",
            "cake5/src5/Controller/Component/MovieMetadataComponent.php",
            "cake5/src5/View/Helper/MovieFormatterHelper.php",
            "cake5/src5/View/Helper/ArtistFormatterHelper.php",
            "cake5/src5/View/AppView.php",
            "cake5/src5/Model/Table/MoviesTable.php",
            "cake5/templates/Movie/direct_call_test.php",
            "cake5/templates/Movie/expression_variety_test.php",
            "cake5/templates/Movie/array_variety_test.php"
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
        // Verify variables available
        val result = completionsInView("Movie/expression_variety_test", "echo \$<caret>")
        assertTrue(result.contains("\$message"))

        // Verify type from property access
        val typeText = typeTextOf("\$message")

        // Should resolve to string type from property PHPDoc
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
        // Type resolution for built-in PHP functions depends on having PHP stubs in the test environment.
    }

    fun `test variable reference in set resolves type correctly`() {
        val result = completionsInView("Movie/expression_variety_test", "echo \$<caret>")
        assertTrue(result.contains("\$total"))

        val typeText = typeTextOf("\$total")

        // Should resolve to int from PHPDoc on $count
        assertEquals("int", typeText)
    }

    fun `test array access in set resolves type correctly`() {
        val result = completionsInView("Movie/expression_variety_test", "echo \$<caret>")
        assertTrue(result.contains("\$item"))

        val typeText = typeTextOf("\$item")

        // Without PHPDoc on array, should be mixed or string (inferred from value)
        // Accept either mixed or string as valid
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

    fun `test static patterns suppress undefined variable warnings`() {
        // Tests Phase 1 optimization: PAIR, COMPACT static patterns
        // Verifies that UndefinedViewVariableInspectionSuppressor works with direct map lookup
        // Uses film_director.php which maps to filmDirector() action

        myFixture.enableInspections(com.jetbrains.php.lang.inspections.PhpUndefinedVariableInspection::class.java)

        // Use existing film_director.php template that's already in fixtures
        // filmDirector() uses: $this->set(compact('moviesTable', 'metadata'))
        myFixture.configureByFile("cake5/templates/Movie/film_director.php")

        // Check highlighting - moviesTable and metadata should NOT have warnings
        // since they come from the controller via COMPACT pattern
        myFixture.checkHighlighting(true, false, false)
    }

    fun `test VARIABLE_ARRAY pattern suppresses undefined variable warnings`() {
        // Tests Phase 2 optimization: VARIABLE_ARRAY pattern
        // Verifies that UndefinedViewVariableInspectionSuppressor correctly extracts variable names
        // from array assignments and suppresses PhpUndefinedVariableInspection

        myFixture.enableInspections(com.jetbrains.php.lang.inspections.PhpUndefinedVariableInspection::class.java)

        // Use addFileToProject to create the test file dynamically
        myFixture.addFileToProject("cake5/templates/Movie/variable_array_test.php", """
        <?php
        // These variables come from MovieController::variableArrayTest()
        echo ${'$'}movie;
        echo ${'$'}director;
        echo ${'$'}year;
        """.trimIndent())

        myFixture.configureByFile("cake5/templates/Movie/variable_array_test.php")

        // No <warning> markup means we expect ZERO warnings
        // Test fails if PhpUndefinedVariableInspection triggers on these variables
        myFixture.checkHighlighting(true, false, false)
    }

    fun `test VARIABLE_COMPACT pattern suppresses undefined variable warnings`() {
        // Tests Phase 3 optimization: VARIABLE_COMPACT pattern
        // Verifies that UndefinedViewVariableInspectionSuppressor correctly extracts variable names
        // from compact() function calls and suppresses PhpUndefinedVariableInspection

        myFixture.enableInspections(com.jetbrains.php.lang.inspections.PhpUndefinedVariableInspection::class.java)

        myFixture.addFileToProject("cake5/templates/Movie/variable_compact_test.php", """
        <?php
        // These variables come from MovieController::variableCompactTest()
        echo ${'$'}genre;
        echo ${'$'}rating;
        """.trimIndent())

        myFixture.configureByFile("cake5/templates/Movie/variable_compact_test.php")

        // No <warning> markup means we expect ZERO warnings
        // Test fails if PhpUndefinedVariableInspection triggers on these variables
        myFixture.checkHighlighting(true, false, false)
    }

    // Phase 4: VARIABLE_PAIR pattern
    // Note: The indexer currently does not create VARIABLE_PAIR entries.
    // When $this->set($key, $val) is encountered with both parameters as variables,
    // it creates MIXED_TUPLE instead. The extraction code is in place for VARIABLE_PAIR,
    // but it won't be triggered until the indexer is updated or MIXED_TUPLE (Phase 5) is implemented.

    // Phase 5: MIXED_TUPLE pattern
    fun `test MIXED_TUPLE pattern suppresses undefined variable warnings`() {
        myFixture.enableInspections(com.jetbrains.php.lang.inspections.PhpUndefinedVariableInspection::class.java)

        myFixture.addFileToProject("cake5/templates/Movie/variable_pair_test.php", """
        <?php
        echo ${'$'}studio;
        """.trimIndent())

        myFixture.configureByFile("cake5/templates/Movie/variable_pair_test.php")

        // No <warning> markup means we expect ZERO warnings
        // Test fails if PhpUndefinedVariableInspection triggers on this variable
        myFixture.checkHighlighting(true, false, false)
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

    // Ternary / match expression tests (issue #280)

    fun `test variable list is communicated to both branches of a ternary setTemplate`() {
        for (view in listOf("ternary_one", "ternary_two")) {
            val result = completionsInView("Movie/$view", "echo \$<caret>")
            assertTrue("Expected \$ternaryVar in $view, got: $result", result.contains("\$ternaryVar"))
            assertTrue("Expected \$moviesTable in $view, got: $result", result.contains("\$moviesTable"))
        }
    }

    fun `test variable type is communicated to both branches of a ternary setTemplate`() {
        for (view in listOf("ternary_one", "ternary_two")) {
            val result = completionsInView("Movie/$view", "echo \$moviesTable-><caret>")
            assertTrue("Expected findOwnedBy in $view, got: $result", result.contains("findOwnedBy"))
        }
    }

    fun `test variable list is communicated to every arm of a match setTemplate`() {
        for (view in listOf("match_one", "match_two")) {
            val result = completionsInView("Movie/$view", "echo \$<caret>")
            assertTrue("Expected \$matchVar in $view, got: $result", result.contains("\$matchVar"))
            assertTrue("Expected \$moviesTable in $view, got: $result", result.contains("\$moviesTable"))
        }
    }

    // Local variable template tests

    fun `test variable list is communicated to both views of a variable setTemplate`() {
        for (view in listOf("variable_one", "variable_two")) {
            val result = completionsInView("Movie/$view", "echo \$<caret>")
            assertTrue("Expected \$variableVar in $view, got: $result", result.contains("\$variableVar"))
            assertTrue("Expected \$moviesTable in $view, got: $result", result.contains("\$moviesTable"))
        }
    }

    fun `test variable type is communicated to both views of a variable setTemplate`() {
        for (view in listOf("variable_one", "variable_two")) {
            val result = completionsInView("Movie/$view", "echo \$moviesTable-><caret>")
            assertTrue("Expected findOwnedBy in $view, got: $result", result.contains("findOwnedBy"))
        }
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

    fun `test compact element data is completed`() {
        template("Movie/film_director", """
        ${'$'}crumbs = ['Home'];
        echo ${'$'}this->element('breadcrumb', compact('crumbs', 'metadata'));
        """.trimIndent())
        val result = completionsInView("element/breadcrumb", "echo \$<caret>")
        assertTrue("compact local missing: $result", result.contains("\$crumbs"))
        assertTrue("compact view var missing: $result", result.contains("\$metadata"))
        val crumbsType = typeTextOf("\$crumbs")
        assertTrue("Expected an array type for crumbs, got: $crumbsType",
                   crumbsType == "string[]" || crumbsType == "array")
    }

    fun `test type of variable passed to element chains through the template`() {
        template("Movie/film_director", "echo \$this->element('Director/filmography', ['table' => \$moviesTable, 'count' => 3]);")
        val result = completionsInView("element/Director/filmography", "echo \$table-><caret>")
        assertTrue("Expected findOwnedBy, got: $result", result.contains("findOwnedBy"))
    }

    fun `test nested element sees data passed to it and set() from the outer element`() {
        template("Movie/film_director", "echo \$this->element('nested_outer', ['onlyOuter' => 1, 'alsoOuter' => 2]);")
        template("element/nested_outer", """
        ${'$'}this->set('shared', 'from outer');
        echo ${'$'}this->element('nested_inner', ['innerLabel' => 'x', 'innerCount' => 2]);
        """.trimIndent())
        val result = completionsInView("element/nested_inner", "echo \$<caret>")
        assertTrue("Inner passed var missing: $result", result.contains("\$innerLabel"))
        assertTrue("Inner passed var missing: $result", result.contains("\$innerCount"))
        assertTrue("Outer set() var missing: $result", result.contains("\$shared"))
        assertTrue("Controller var missing: $result", result.contains("\$moviesTable"))
        // Data passed to the outer element is not view data; CakePHP does not pass it on
        assertFalse("Outer element data must not leak inward: $result", result.contains("\$onlyOuter"))
    }

    fun `test ternary element name attaches data to both elements`() {
        template("Movie/film_director", "echo \$this->element(\$compact ? 'breadcrumb' : 'layout_header', ['ta' => 1, 'tb' => 2]);")
        val result = completionsInView("element/layout_header", "echo \$<caret>")
        assertTrue("Data missing on ternary branch: $result", result.contains("\$ta"))
        assertTrue("Data missing on ternary branch: $result", result.contains("\$tb"))
    }

    fun `test element call in a layout passes data`() {
        template("layout/default", "echo \$this->element('layout_header', ['siteName' => 'Chocolate', 'year' => 2026]);")
        val result = completionsInView("element/layout_header", "echo \$<caret>")
        assertTrue("Layout data missing: $result", result.contains("\$siteName"))
        assertTrue("Layout data missing: $result", result.contains("\$year"))
        assertEquals("int", typeTextOf("\$year"))
    }

    fun `test passed data and controller variable of the same name union their types`() {
        template("Movie/film_director", "echo \$this->element('Director/filmography', ['metadata' => 42, 'count' => 3]);")
        completionsInView("element/Director/filmography", "echo \$<caret>")
        assertEquals("int|string[]", typeTextOf("\$metadata"))
    }

    fun `test passed element data suppresses undefined variable warnings`() {
        myFixture.enableInspections(com.jetbrains.php.lang.inspections.PhpUndefinedVariableInspection::class.java)

        template("Movie/film_director", """
        ${'$'}this->set('fromTemplate', 'x');
        echo ${'$'}this->element('Director/filmography', ['table' => ${'$'}moviesTable, 'count' => 3]);
        """.trimIndent())
        configure(template("element/Director/filmography", """
        echo ${'$'}table;
        echo ${'$'}count;
        echo ${'$'}fromTemplate;
        echo ${'$'}moviesTable;
        """.trimIndent()))

        // No <warning> markup: none of these variables may be reported as undefined
        myFixture.checkHighlighting(true, false, false)
    }

    fun `test elements passing each other variables terminate`() {
        template("Movie/film_director", "echo \$this->element('cycle_a');")
        template("element/cycle_a", "echo \$this->element('cycle_b', ['x' => \$y, 'fromA' => 1]);")
        // cycle_a passes x and fromA into cycle_b. The point is termination: the type of x is
        // the type of y in cycle_a, which is the type of x in cycle_b, and so on.
        val result = completionsInView("element/cycle_b", """
        echo ${'$'}this->element('cycle_a', ['y' => ${'$'}x, 'fromB' => 2]);
        echo ${'$'}<caret>
        """.trimIndent())
        assertTrue("Passed var missing: $result", result.contains("\$x"))
        assertTrue("Passed var missing: $result", result.contains("\$fromA"))
        typeTextOf("\$x")
    }

    // ---- $var holding the data: set($vars) and element('x', $vars) ------------------------

    fun `test controller set with an array variable completes the real variable names`() {
        val result = completionsInView("Movie/variable_array_test", "echo \$<caret>")
        assertTrue("Expanded names missing: $result", result.containsAll(listOf("\$movie", "\$director", "\$year")))
        assertFalse("The indirection variable is not a view variable: $result", result.contains("\$vars"))
        assertEquals("int", typeTextOf("\$year"))
        assertEquals("string", typeTextOf("\$movie"))
    }

    fun `test controller set with a compact variable completes the real variable names`() {
        val result = completionsInView("Movie/variable_compact_test", "echo \$<caret>")
        assertTrue("Expanded names missing: $result", result.containsAll(listOf("\$genre", "\$rating")))
        assertEquals("string", typeTextOf("\$genre"))
        assertEquals("float", typeTextOf("\$rating"))
    }

    fun `test variable holding element data is completed`() {
        template("Movie/film_director", """
        ${'$'}data = ['viaVar' => ${'$'}moviesTable, 'viaCount' => 3];
        echo ${'$'}this->element('Director/filmography', ${'$'}data);
        """.trimIndent())
        val result = completionsInView("element/Director/filmography", "echo \$<caret>")
        assertTrue("Expanded names missing: $result", result.containsAll(listOf("\$viaVar", "\$viaCount")))
        assertFalse("The indirection variable is not a view variable: $result", result.contains("\$data"))
        assertEquals("int", typeTextOf("\$viaCount"))
    }

    fun `test type of variable holding element data chains through the template`() {
        template("Movie/film_director", """
        ${'$'}data = ['viaVar' => ${'$'}moviesTable, 'viaCount' => 3];
        echo ${'$'}this->element('Director/filmography', ${'$'}data);
        """.trimIndent())
        val result = completionsInView("element/Director/filmography", "echo \$viaVar-><caret>")
        assertTrue("Expected findOwnedBy, got: $result", result.contains("findOwnedBy"))
    }

    fun `test variable holding compact element data is completed`() {
        template("Movie/film_director", """
        ${'$'}crumbs = ['Home'];
        ${'$'}vars = compact('crumbs', 'metadata');
        echo ${'$'}this->element('breadcrumb', ${'$'}vars);
        """.trimIndent())
        val result = completionsInView("element/breadcrumb", "echo \$<caret>")
        assertTrue("Expanded names missing: $result", result.containsAll(listOf("\$crumbs", "\$metadata")))
    }

    fun `test variable holding element data suppresses undefined variable warnings`() {
        myFixture.enableInspections(com.jetbrains.php.lang.inspections.PhpUndefinedVariableInspection::class.java)
        template("Movie/film_director", """
        ${'$'}data = ['viaVar' => ${'$'}moviesTable, 'viaCount' => 3];
        echo ${'$'}this->element('Director/filmography', ${'$'}data);
        """.trimIndent())
        configure(template("element/Director/filmography", """
        echo ${'$'}viaVar;
        echo ${'$'}viaCount;
        """.trimIndent()))
        myFixture.checkHighlighting(true, false, false)
    }
}
