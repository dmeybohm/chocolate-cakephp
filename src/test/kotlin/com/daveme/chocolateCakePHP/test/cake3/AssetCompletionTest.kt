package com.daveme.chocolateCakePHP.test.cake3


class AssetCompletionTest : Cake3BaseTestCase() {
    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake3/src/Controller/AppController.php",
            "cake3/src/View/AppView.php",
            "cake3/src/Template/Movie/artist.ctp",
            "cake3/webroot/css/movie.css",
            "cake3/webroot/js/movie.js",
            "cake3/webroot/img/pluginIcon.svg",
        )
    }

    fun `test completing css assets`() {
        configure(template("Movie/artist", """
        ${'$'}this->Html->css('<caret>');
        """.trimIndent()))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertNotEmpty(result)
        assertTrue(result!!.contains("movie"))
    }

    fun `test completing js assets`() {
        configure(template("Movie/artist", """
        ${'$'}this->Html->script('<caret>');
        """.trimIndent()))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertNotEmpty(result)
        assertTrue(result!!.contains("movie"))
    }

    fun `test completing image assets`() {
        configure(template("Movie/artist", """
        ${'$'}this->Html->image('<caret>');
        """.trimIndent()))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertNotEmpty(result)
        assertTrue(result!!.contains("pluginIcon.svg"))
    }

    fun `test other methods are not affected`() {
        configure(template("Movie/artist", """
        ${'$'}this->Html->notCss('<caret>');
        """.trimIndent()))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertFalse(result!!.contains("movie"))
    }

    fun `test completing css assets in array`() {
        configure(template("Movie/artist", """
        ${'$'}this->Html->css(['<caret>']);
        """.trimIndent()))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertNotEmpty(result)
        assertTrue(result!!.contains("movie"))
    }

    fun `test completing multiple css assets in array`() {
        configure(template("Movie/artist", """
        ${'$'}this->Html->css(['movie', '<caret>']);
        """.trimIndent()))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertNotEmpty(result)
        assertTrue(result!!.contains("movie"))
    }

    fun `test completing js assets in array`() {
        configure(template("Movie/artist", """
        ${'$'}this->Html->script(['<caret>']);
        """.trimIndent()))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertNotEmpty(result)
        assertTrue(result!!.contains("movie"))
    }

    fun `test completing image assets in array`() {
        configure(template("Movie/artist", """
        ${'$'}this->Html->image(['<caret>']);
        """.trimIndent()))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertNotEmpty(result)
        assertTrue(result!!.contains("pluginIcon.svg"))
    }

    fun `test no completion in second parameter options array`() {
        configure(template("Movie/artist", """
        ${'$'}this->Html->css(['movie'], ['block' => '<caret>']);
        """.trimIndent()))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        // Should NOT contain asset files
        assertFalse(result!!.contains("movie"))
    }
}
