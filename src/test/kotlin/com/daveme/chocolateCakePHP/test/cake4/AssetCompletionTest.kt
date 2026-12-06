package com.daveme.chocolateCakePHP.test.cake4


class AssetCompletionTest : Cake4BaseTestCase() {
    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake4/src4/Controller/AppController.php",
            "cake4/src4/View/AppView.php",
            "cake4/templates/Movie/artist.php",
            "cake4/webroot/css/movie.css",
            "cake4/webroot/js/movie.js",
            "cake4/webroot/img/pluginIcon.svg",
        )
    }

    fun `test completing css assets`() {
        configure(template("Movie/artist", """
        ${'$'}this->Html->css('<caret>');
        """.trimIndent()))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("movie"))
    }

    fun `test completing js assets`() {
        configure(template("Movie/artist", """
        ${'$'}this->Html->script('<caret>');
        """.trimIndent()))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("movie"))
    }

    fun `test completing image assets`() {
        configure(template("Movie/artist", """
        ${'$'}this->Html->image('<caret>');
        """.trimIndent()))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("pluginIcon.svg"))
    }

    fun `test other methods are not affected`() {
        configure(template("Movie/artist", """
        ${'$'}this->Html->notCss('<caret>');
        """.trimIndent()))

        val result = completions()
        assertFalse(result.contains("movie"))
    }

    fun `test completing css assets in array`() {
        configure(template("Movie/artist", """
        ${'$'}this->Html->css(['<caret>']);
        """.trimIndent()))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("movie"))
    }

    fun `test completing multiple css assets in array`() {
        configure(template("Movie/artist", """
        ${'$'}this->Html->css(['movie', '<caret>']);
        """.trimIndent()))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("movie"))
    }

    fun `test completing js assets in array`() {
        configure(template("Movie/artist", """
        ${'$'}this->Html->script(['<caret>']);
        """.trimIndent()))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("movie"))
    }

    fun `test completing image assets in array`() {
        configure(template("Movie/artist", """
        ${'$'}this->Html->image(['<caret>']);
        """.trimIndent()))

        val result = completions()
        assertNotEmpty(result)
        assertTrue(result.contains("pluginIcon.svg"))
    }

    fun `test no completion in second parameter options array`() {
        configure(template("Movie/artist", """
        ${'$'}this->Html->css(['movie'], ['block' => '<caret>']);
        """.trimIndent()))

        val result = completions()
        // Should NOT contain asset files
        assertFalse(result.contains("movie"))
    }
}
