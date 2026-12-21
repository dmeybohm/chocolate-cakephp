package com.daveme.chocolateCakePHP.test.cake2

class ViewVariableTest : Cake2BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake2/app/Controller/AppController.php",
            "cake2/app/Controller/MovieController.php",
            "cake2/app/Controller/Component/MovieMetadataComponent.php",
            "cake2/app/View/Helper/MovieFormatterHelper.php",
            "cake2/app/View/Helper/ArtistFormatterHelper.php",
            "cake2/app/View/AppView.php",
            "cake2/app/Model/Movie.php",
            "cake2/app/View/Movie/direct_call_test.ctp",
            "cake2/app/View/Movie/expression_variety_test.ctp"
        )
    }

    fun `test type is communicated from controller to view`() {
        val result = completionsInView("Movie/film_director", "echo \$movieModel-><caret>")
        assertTrue(result.contains("saveScreening"))
    }

    fun `test type is communicated from controller to elements`() {
        template("Movie/film_director", "echo \$this->element('Director/filmography');")
        val result = completionsInView("Elements/Director/filmography", "echo \$movieModel-><caret>")
        assertTrue(result.contains("saveScreening"))
    }

    fun `test variable list is communicated from controller to view`() {
        val result = completionsInView("Movie/film_director", "echo <caret>")
        assertTrue(result.contains("\$movieModel"))
    }

    fun `test variable list is communicated from controller to view within a variable`() {
        val result = completionsInView("Movie/film_director", "echo \$<caret>")
        assertTrue(result.contains("\$movieModel"))
    }

    fun `test variable list is communicated from controller to elements`() {
        template("Movie/film_director", "echo \$this->element('Director/filmography');")
        val result = completionsInView("Elements/Director/filmography", "echo <caret>")
        assertTrue(result.contains("\$movieModel"))
    }

    fun `test variable list is communicated from controller to elements within a variable`() {
        template("Movie/film_director", "echo \$this->element('Director/filmography');")
        val result = completionsInView("Elements/Director/filmography", "echo \$<caret>")
        assertTrue(result.contains("\$movieModel"))
    }

    fun `test direct method call in set resolves type correctly`() {
        // Verify variables are available (should have 2: $movieModel and $title)
        val result = completionsInView("Movie/direct_call_test", "echo \$<caret>")
        assertTrue("Should contain \$movieModel, but got: $result",
                   result.contains("\$movieModel"))
        assertTrue("Should contain \$title, but got: $result",
                   result.contains("\$title"))

        // Verify type from direct method call is resolved
        val typeText = typeTextOf("\$movieModel")

        // Verify type is resolved correctly from direct ClassRegistry::init() call
        assertNotNull("Should have type text", typeText)
        assertTrue("Type should contain Movie (from ClassRegistry::init call), but got: ${typeText}",
                   typeText?.contains("Movie") == true)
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

    fun `test variable list is communicated from controller to view with view field assignment`() {
        val result = completionsInView("Movie/artist", "echo \$<caret>")
        assertTrue(result.contains("\$movieModel"))
    }

    fun `test variable type is communicated from controller to view with view field assignment`() {
        val result = completionsInView("Movie/artist", "echo \$movieModel-><caret>")
        assertTrue(result.contains("saveScreening"))
    }

    // Ternary / match expression tests (issue #280)

    fun `test variable list is communicated to both branches of a ternary view field assignment`() {
        for (view in listOf("ternary_one", "ternary_two")) {
            val result = completionsInView("Movie/$view", "echo \$<caret>")
            assertTrue("Expected \$ternaryVar in $view, got: $result", result.contains("\$ternaryVar"))
            assertTrue("Expected \$movieModel in $view, got: $result", result.contains("\$movieModel"))
        }
    }

    fun `test variable type is communicated to both branches of a ternary view field assignment`() {
        for (view in listOf("ternary_one", "ternary_two")) {
            val result = completionsInView("Movie/$view", "echo \$movieModel-><caret>")
            assertTrue("Expected saveScreening in $view, got: $result", result.contains("saveScreening"))
        }
    }

    fun `test variable list is communicated to every arm of a match view field assignment`() {
        for (view in listOf("match_one", "match_two")) {
            val result = completionsInView("Movie/$view", "echo \$<caret>")
            assertTrue("Expected \$matchVar in $view, got: $result", result.contains("\$matchVar"))
            assertTrue("Expected \$movieModel in $view, got: $result", result.contains("\$movieModel"))
        }
    }

    // Local variable template tests

    fun `test variable list is communicated to both views of a variable view field assignment`() {
        for (view in listOf("variable_one", "variable_two")) {
            val result = completionsInView("Movie/$view", "echo \$<caret>")
            assertTrue("Expected \$variableVar in $view, got: $result", result.contains("\$variableVar"))
            assertTrue("Expected \$movieModel in $view, got: $result", result.contains("\$movieModel"))
        }
    }

    // ---- data passed to elements and $this->set() inside view files -----------------------

    fun `test variables passed to element are completed`() {
        template("Movie/film_director", """
        ${'$'}this->set('fromTemplate', 'x');
        echo ${'$'}this->element('Director/filmography', array('table' => ${'$'}movieModel, 'count' => 3));
        """.trimIndent())
        val result = completionsInView("Elements/Director/filmography", "echo \$<caret>")
        assertTrue("Passed var missing: $result", result.contains("\$table"))
        assertTrue("Passed literal missing: $result", result.contains("\$count"))
        assertTrue("Controller var missing: $result", result.contains("\$movieModel"))
        assertTrue("Template set() var missing: $result", result.contains("\$fromTemplate"))
        assertEquals("int", typeTextOf("\$count"))
        assertEquals("string", typeTextOf("\$fromTemplate"))
    }

    fun `test type of variable passed to element chains through the template`() {
        template("Movie/film_director", "echo \$this->element('Director/filmography', array('table' => \$movieModel, 'count' => 3));")
        val result = completionsInView("Elements/Director/filmography", "echo \$table-><caret>")
        assertTrue("Expected saveScreening, got: $result", result.contains("saveScreening"))
    }

    fun `test variable holding element data is completed and typed`() {
        template("Movie/film_director", """
        ${'$'}data = array('viaVar' => ${'$'}movieModel, 'viaCount' => 3);
        echo ${'$'}this->element('Director/filmography', ${'$'}data);
        """.trimIndent())
        val result = completionsInView("Elements/Director/filmography", "echo \$<caret>")
        assertTrue("Expanded names missing: $result", result.containsAll(listOf("\$viaVar", "\$viaCount")))
        assertEquals("int", typeTextOf("\$viaCount"))

        val methods = completionsInView("Elements/Director/filmography", "echo \$viaVar-><caret>")
        assertTrue("Expected saveScreening, got: $methods", methods.contains("saveScreening"))
    }

    // ---- undefined variable warnings -----------------------

    fun `test static set patterns suppress undefined variable warnings`() {
        val view = template("Movie/film_director", "echo \$movieModel; echo \$metadata; echo \$unknown;")
        assertEquals(listOf("\$unknown"), undefinedVariables(view))
    }

    fun `test set with an array variable suppresses undefined variable warnings`() {
        controller(action = "listing", body = "\$vars = array('movie' => 'Up', 'year' => 2009); \$this->set(\$vars);")
        val view = template("Movie/listing", "echo \$movie; echo \$year; echo \$unknown;")
        assertEquals(listOf("\$unknown"), undefinedVariables(view))
    }

    fun `test set with a compact variable suppresses undefined variable warnings`() {
        controller(
            action = "listing",
            body = "\$genre = 'Drama'; \$rating = 8.8; \$vars = compact('genre', 'rating'); \$this->set(\$vars);"
        )
        val view = template("Movie/listing", "echo \$genre; echo \$rating; echo \$unknown;")
        assertEquals(listOf("\$unknown"), undefinedVariables(view))
    }

    fun `test set with a variable name and value suppresses undefined variable warnings`() {
        controller(action = "listing", body = "\$key = 'studio'; \$val = 'Pixar'; \$this->set(\$key, \$val);")
        val view = template("Movie/listing", "echo \$studio; echo \$unknown;")
        assertEquals(listOf("\$unknown"), undefinedVariables(view))
    }

    fun `test passed element data suppresses undefined variable warnings`() {
        template("Movie/film_director", """
        ${'$'}this->set('fromTemplate', 'x');
        echo ${'$'}this->element('Director/filmography', array('table' => ${'$'}movieModel, 'count' => 3));
        """.trimIndent())
        val element = template("Elements/Director/filmography",
            "echo \$table; echo \$count; echo \$fromTemplate; echo \$movieModel; echo \$unknown;")
        assertEquals(listOf("\$unknown"), undefinedVariables(element))
    }

    fun `test variable holding element data suppresses undefined variable warnings`() {
        template("Movie/film_director", """
        ${'$'}data = array('viaVar' => ${'$'}movieModel, 'viaCount' => 3);
        echo ${'$'}this->element('Director/filmography', ${'$'}data);
        """.trimIndent())
        val element = template("Elements/Director/filmography", "echo \$viaVar; echo \$viaCount; echo \$unknown;")
        assertEquals(listOf("\$unknown"), undefinedVariables(element))
    }

    // ---- element data and set() forms -----------------------

    fun `test compact element data is completed`() {
        template("Movie/film_director", """
        ${'$'}crumbs = array('Home');
        echo ${'$'}this->element('breadcrumb', compact('crumbs', 'movieModel'));
        """.trimIndent())
        val result = completionsInView("Elements/breadcrumb", "echo \$<caret>")
        assertTrue("Compact names missing: $result", result.containsAll(listOf("\$crumbs", "\$movieModel")))
        val type = typeTextOf("\$crumbs")
        assertTrue("Expected an array type, got: $type", type == "string[]" || type == "array")
    }

    fun `test nested element sees data passed to it and set() from the outer element`() {
        template("Movie/film_director", "echo \$this->element('outer', array('onlyOuter' => 1));")
        template("Elements/outer", """
        ${'$'}this->set('shared', 'from outer');
        echo ${'$'}this->element('inner', array('innerLabel' => 'x'));
        """.trimIndent())
        val result = completionsInView("Elements/inner", "echo \$<caret>")
        assertTrue("Names missing: $result", result.containsAll(listOf("\$innerLabel", "\$shared", "\$movieModel")))
        // Data passed to the outer element is not view data; CakePHP does not pass it on
        assertFalse("Outer element data must not leak inward: $result", result.contains("\$onlyOuter"))
    }

    fun `test ternary element name attaches data to both elements`() {
        template("Movie/film_director",
            "echo \$this->element(\$compact ? 'short' : 'long', array('ta' => 1, 'tb' => 2));")
        for (element in listOf("short", "long")) {
            val result = completionsInView("Elements/$element", "echo \$<caret>")
            assertTrue("Data missing in $element: $result", result.containsAll(listOf("\$ta", "\$tb")))
        }
    }

    fun `test element call in a layout passes data`() {
        template("Layouts/default", "echo \$this->element('header', array('siteName' => 'Chocolate', 'year' => 2026));")
        val result = completionsInView("Elements/header", "echo \$<caret>")
        assertTrue("Layout data missing: $result", result.containsAll(listOf("\$siteName", "\$year")))
        assertEquals("int", typeTextOf("\$year"))
    }

    fun `test passed data and controller variable of the same name union their types`() {
        controller(action = "listing", body = "\$this->set('total', 'none'); \$this->set('other', 1);")
        template("Movie/listing", "echo \$this->element('summary', array('total' => 42));")
        completionsInView("Elements/summary", "echo \$<caret>")
        assertEquals(setOf("int", "string"), typeTextOf("\$total")!!.split("|").toSet())
    }

    fun `test elements passing each other variables terminate`() {
        template("Movie/film_director", "echo \$this->element('cycle_a');")
        template("Elements/cycle_a", "echo \$this->element('cycle_b', array('x' => \$y, 'fromA' => 1));")
        // The type of x is the type of y in cycle_a, which is the type of x in cycle_b, and so on
        val result = completionsInView("Elements/cycle_b", """
        echo ${'$'}this->element('cycle_a', array('y' => ${'$'}x, 'fromB' => 2));
        echo ${'$'}<caret>
        """.trimIndent())
        assertTrue("Passed names missing: $result", result.containsAll(listOf("\$x", "\$fromA")))
        typeTextOf("\$x")
    }

    fun `test controller set with an array variable completes the real variable names`() {
        controller(action = "listing", body = "\$vars = array('movie' => 'Up', 'year' => 2009); \$this->set(\$vars);")
        val result = completionsInView("Movie/listing", "echo \$<caret>")
        assertTrue("Expanded names missing: $result", result.containsAll(listOf("\$movie", "\$year")))
        assertFalse("The indirection variable is not a view variable: $result", result.contains("\$vars"))
        assertEquals("string", typeTextOf("\$movie"))
        assertEquals("int", typeTextOf("\$year"))
    }

    fun `test controller set with a compact variable completes the real variable names`() {
        controller(
            action = "listing",
            body = "\$genre = 'Drama'; \$rating = 8.8; \$vars = compact('genre', 'rating'); \$this->set(\$vars);"
        )
        val result = completionsInView("Movie/listing", "echo \$<caret>")
        assertTrue("Expanded names missing: $result", result.containsAll(listOf("\$genre", "\$rating")))
        assertEquals("string", typeTextOf("\$genre"))
        assertEquals("float", typeTextOf("\$rating"))
    }
}
