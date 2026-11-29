package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.CakeThreePluginConfig
import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.ThemeConfig
import com.daveme.chocolateCakePHP.test.configureByFilePathAndText
import com.daveme.chocolateCakePHP.view.AssetGotoDeclarationHandler
import com.intellij.psi.PsiFile

class AssetGotoDeclarationTest : Cake5BaseTestCase() {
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
            "cake5/templates/Movie/artist.php",
            "cake5/webroot/css/movie.css",
            "cake5/webroot/js/movie.js",
            "cake5/webroot/img/pluginIcon.svg",
        )
    }

    fun `test can go to css assets`() {
        myFixture.configureByFilePathAndText("cake5/templates/Movie/artist.php", """
        <?php
        ${'$'}this->Html->css('<caret>movie');
        """.trimIndent())
        val handler = AssetGotoDeclarationHandler()
        assertGotoDeclarationHandlerGoesToFilename(handler, "movie.css")
    }

    fun `test other methods are not affected`() {
        myFixture.configureByFilePathAndText("cake5/templates/Movie/artist.php", """
        <?php
        ${'$'}this->Html->notCss('<caret>movie');
        """.trimIndent())
        val handler = AssetGotoDeclarationHandler()
        val targets = gotoDeclarationHandlerTargets(handler)
        assertNotNull(targets)
        assertEmpty(targets!!)
    }

    fun `test can go to js assets`() {
        myFixture.configureByFilePathAndText("cake5/templates/Movie/artist.php", """
        <?php
        ${'$'}this->Html->script('<caret>movie');
        """.trimIndent())
        val handler = AssetGotoDeclarationHandler()
        assertGotoDeclarationHandlerGoesToFilename(handler, "movie.js")
    }

    fun `test can go to img assets`() {
        myFixture.configureByFilePathAndText("cake5/templates/Movie/artist.php", """
        <?php
        ${'$'}this->Html->image('<caret>pluginIcon.svg');
        """.trimIndent())
        assertGotoDeclarationHandlerGoesToFilename(AssetGotoDeclarationHandler(), "pluginIcon.svg")
    }

    fun `test can go to css assets in array`() {
        myFixture.configureByFilePathAndText("cake5/templates/Movie/artist.php", """
        <?php
        ${'$'}this->Html->css(['<caret>movie']);
        """.trimIndent())
        val handler = AssetGotoDeclarationHandler()
        assertGotoDeclarationHandlerGoesToFilename(handler, "movie.css")
    }

    fun `test can go to js assets in array`() {
        myFixture.configureByFilePathAndText("cake5/templates/Movie/artist.php", """
        <?php
        ${'$'}this->Html->script(['<caret>movie']);
        """.trimIndent())
        val handler = AssetGotoDeclarationHandler()
        assertGotoDeclarationHandlerGoesToFilename(handler, "movie.js")
    }

    fun `test can go to image assets in array`() {
        myFixture.configureByFilePathAndText("cake5/templates/Movie/artist.php", """
        <?php
        ${'$'}this->Html->image(['<caret>pluginIcon.svg']);
        """.trimIndent())
        val handler = AssetGotoDeclarationHandler()
        assertGotoDeclarationHandlerGoesToFilename(handler, "pluginIcon.svg")
    }

    fun `test can go to second element in array`() {
        myFixture.configureByFilePathAndText("cake5/templates/Movie/artist.php", """
        <?php
        ${'$'}this->Html->css(['forms', '<caret>movie']);
        """.trimIndent())
        val handler = AssetGotoDeclarationHandler()
        assertGotoDeclarationHandlerGoesToFilename(handler, "movie.css")
    }

    fun `test does not navigate on empty string in array`() {
        myFixture.configureByFilePathAndText("cake5/templates/Movie/artist.php", """
        <?php
        ${'$'}this->Html->css(['<caret>']);
        """.trimIndent())
        val handler = AssetGotoDeclarationHandler()
        val targets = gotoDeclarationHandlerTargets(handler)
        assertNotNull(targets)
        assertEmpty(targets!!)
    }

    private fun targetPaths(viewPath: String, call: String): List<String> {
        myFixture.configureByFilePathAndText(viewPath, "<?php\n$call\n")
        val targets = gotoDeclarationHandlerTargets(AssetGotoDeclarationHandler()) ?: return emptyList()
        return targets.mapNotNull { (it as? PsiFile)?.virtualFile?.path?.substringAfter("/cake5/") }
    }

    private fun configurePluginsAndTheme() {
        val settings = Settings.getInstance(project)
        val state = settings.state.copy()
        state.pluginConfigs = listOf(
            CakeThreePluginConfig(pluginName = "TestPlugin", namespace = "\\TestPlugin", pluginPath = "plugins/TestPlugin"),
            CakeThreePluginConfig(namespace = "\\Acme\\Vendored", pluginPath = "plugins/Vendored"),
        )
        state.themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/MyTheme"))
        settings.loadState(state)
    }

    fun `test name with its extension already present`() {
        assertEquals(listOf("webroot/css/movie.css"),
            targetPaths("cake5/templates/Movie/artist.php", "\$this->Html->css('<caret>movie.css');"))
    }

    fun `test query string is not part of the file name`() {
        myFixture.addFileToProject("cake5/webroot/img/logo.png", "")
        assertEquals(listOf("webroot/css/movie.css"),
            targetPaths("cake5/templates/Movie/artist.php", "\$this->Html->css('<caret>movie.css?v=1');"))
        assertEquals(listOf("webroot/img/logo.png"),
            targetPaths("cake5/templates/Movie/artist.php", "\$this->Html->image('<caret>logo.png?v=1');"))
    }

    fun `test query string stops the extension being added`() {
        assertEmpty(targetPaths("cake5/templates/Movie/artist.php", "\$this->Html->css('<caret>movie?v=1');"))
    }

    fun `test leading slash is relative to the webroot`() {
        myFixture.addFileToProject("cake5/webroot/vendor/x.css", "")
        assertEquals(listOf("webroot/vendor/x.css"),
            targetPaths("cake5/templates/Movie/artist.php", "\$this->Html->css('<caret>/vendor/x');"))
    }

    fun `test external url resolves to nothing`() {
        assertEmpty(targetPaths("cake5/templates/Movie/artist.php", "\$this->Html->css('<caret>https://example.com/movie');"))
        assertEmpty(targetPaths("cake5/templates/Movie/artist.php", "\$this->Html->css('<caret>//example.com/movie');"))
    }

    fun `test unprefixed name in a plugin view is the app asset`() {
        configurePluginsAndTheme()
        myFixture.addFileToProject("cake5/plugins/TestPlugin/webroot/css/movie.css", "")
        assertEquals(listOf("webroot/css/movie.css"),
            targetPaths("cake5/plugins/TestPlugin/templates/TestController/index.php", "\$this->Html->css('<caret>movie');"))
    }

    fun `test vendor namespaced plugin prefix`() {
        configurePluginsAndTheme()
        myFixture.addFileToProject("cake5/plugins/Vendored/webroot/css/vendored.css", "")
        assertEquals(listOf("plugins/Vendored/webroot/css/vendored.css"),
            targetPaths("cake5/templates/Movie/artist.php", "\$this->Html->css('<caret>Acme/Vendored.vendored');"))
    }

    fun `test name a theme shadows offers both files`() {
        configurePluginsAndTheme()
        myFixture.addFileToProject("cake5/plugins/MyTheme/webroot/css/movie.css", "")
        assertSameElements(
            targetPaths("cake5/templates/Movie/artist.php", "\$this->Html->css('<caret>movie');"),
            "webroot/css/movie.css", "plugins/MyTheme/webroot/css/movie.css"
        )
    }

    fun `test call on a helper other than Html`() {
        assertEquals(listOf("webroot/css/movie.css"),
            targetPaths("cake5/templates/Movie/artist.php", "\$this->MyHtml->css('<caret>movie');"))
    }

}