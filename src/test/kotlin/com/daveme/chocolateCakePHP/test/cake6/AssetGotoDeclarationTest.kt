package com.daveme.chocolateCakePHP.test.cake6

import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.ThemeConfig
import com.daveme.chocolateCakePHP.view.asset.AssetGotoDeclarationHandler
import com.intellij.psi.PsiFile

class AssetGotoDeclarationTest : Cake6BaseTestCase() {
    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake6/src6/Controller/AppController.php",
            "cake6/src6/Controller/MovieController.php",
            "cake6/src6/Controller/Nested/MyNestedController.php",
            "cake6/src6/Controller/Component/MovieMetadataComponent.php",
            "cake6/src6/View/Helper/MovieFormatterHelper.php",
            "cake6/src6/View/Helper/ArtistFormatterHelper.php",
            "cake6/src6/View/AppView.php",
            "cake6/src6/Model/Table/MoviesTable.php",
            "cake6/templates/Movie/artist.php",
            "cake6/webroot/css/movie.css",
            "cake6/webroot/js/movie.js",
            "cake6/webroot/img/pluginIcon.svg",
        )
    }

    fun `test can go to css assets`() {
        configure(template("Movie/artist", "\$this->Html->css('<caret>movie');"))
        assertGoesToFilename<AssetGotoDeclarationHandler>("movie.css")
    }

    fun `test other methods are not affected`() {
        configure(template("Movie/artist", "\$this->Html->notCss('<caret>movie');"))
        assertNoGotoTargets<AssetGotoDeclarationHandler>()
    }

    fun `test can go to js assets`() {
        configure(template("Movie/artist", "\$this->Html->script('<caret>movie');"))
        assertGoesToFilename<AssetGotoDeclarationHandler>("movie.js")
    }

    fun `test can go to img assets`() {
        configure(template("Movie/artist", "\$this->Html->image('<caret>pluginIcon.svg');"))
        assertGoesToFilename<AssetGotoDeclarationHandler>("pluginIcon.svg")
    }

    fun `test can go to css assets in array`() {
        configure(template("Movie/artist", "\$this->Html->css(['<caret>movie']);"))
        assertGoesToFilename<AssetGotoDeclarationHandler>("movie.css")
    }

    fun `test can go to js assets in array`() {
        configure(template("Movie/artist", "\$this->Html->script(['<caret>movie']);"))
        assertGoesToFilename<AssetGotoDeclarationHandler>("movie.js")
    }

    fun `test can go to image assets in array`() {
        configure(template("Movie/artist", "\$this->Html->image(['<caret>pluginIcon.svg']);"))
        assertGoesToFilename<AssetGotoDeclarationHandler>("pluginIcon.svg")
    }

    fun `test can go to second element in array`() {
        configure(template("Movie/artist", "\$this->Html->css(['forms', '<caret>movie']);"))
        assertGoesToFilename<AssetGotoDeclarationHandler>("movie.css")
    }

    fun `test does not navigate on empty string in array`() {
        configure(template("Movie/artist", "\$this->Html->css(['<caret>']);"))
        assertNoGotoTargets<AssetGotoDeclarationHandler>()
    }

    private fun targetPaths(viewPath: String, call: String): List<String> {
        configure(writeFile(viewPath, "<?php\n$call\n"))
        val targets = gotoDeclarationHandlerTargets(AssetGotoDeclarationHandler()) ?: return emptyList()
        return targets.mapNotNull { (it as? PsiFile)?.virtualFile?.path?.substringAfter("/cake6/") }
    }

    private fun configurePluginsAndTheme() {
        val settings = Settings.getInstance(project)
        val state = settings.state.copy()
        state.pluginConfigs = listOf(
            CakeThreeAndLaterPluginConfig(pluginName = "TestPlugin", namespace = "\\TestPlugin", pluginPath = "plugins/TestPlugin"),
            CakeThreeAndLaterPluginConfig(namespace = "\\Acme\\Vendored", pluginPath = "plugins/Vendored"),
        )
        state.themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/MyTheme"))
        settings.loadState(state)
    }

    fun `test name with its extension already present`() {
        assertEquals(listOf("webroot/css/movie.css"),
            targetPaths("cake6/templates/Movie/artist.php", "\$this->Html->css('<caret>movie.css');"))
    }

    fun `test query string is not part of the file name`() {
        writeFile("cake6/webroot/img/logo.png", "")
        assertEquals(listOf("webroot/css/movie.css"),
            targetPaths("cake6/templates/Movie/artist.php", "\$this->Html->css('<caret>movie.css?v=1');"))
        assertEquals(listOf("webroot/img/logo.png"),
            targetPaths("cake6/templates/Movie/artist.php", "\$this->Html->image('<caret>logo.png?v=1');"))
    }

    fun `test query string stops the extension being added`() {
        assertEmpty(targetPaths("cake6/templates/Movie/artist.php", "\$this->Html->css('<caret>movie?v=1');"))
    }

    fun `test leading slash is relative to the webroot`() {
        writeFile("cake6/webroot/vendor/x.css", "")
        assertEquals(listOf("webroot/vendor/x.css"),
            targetPaths("cake6/templates/Movie/artist.php", "\$this->Html->css('<caret>/vendor/x');"))
    }

    fun `test external url resolves to nothing`() {
        assertEmpty(targetPaths("cake6/templates/Movie/artist.php", "\$this->Html->css('<caret>https://example.com/movie');"))
        assertEmpty(targetPaths("cake6/templates/Movie/artist.php", "\$this->Html->css('<caret>//example.com/movie');"))
    }

    fun `test unprefixed name in a plugin view is the app asset`() {
        configurePluginsAndTheme()
        writeFile("cake6/plugins/TestPlugin/webroot/css/movie.css", "")
        assertEquals(listOf("webroot/css/movie.css"),
            targetPaths("cake6/plugins/TestPlugin/templates/TestController/index.php", "\$this->Html->css('<caret>movie');"))
    }

    fun `test vendor namespaced plugin prefix`() {
        configurePluginsAndTheme()
        writeFile("cake6/plugins/Vendored/webroot/css/vendored.css", "")
        assertEquals(listOf("plugins/Vendored/webroot/css/vendored.css"),
            targetPaths("cake6/templates/Movie/artist.php", "\$this->Html->css('<caret>Acme/Vendored.vendored');"))
    }

    fun `test name a theme shadows offers both files`() {
        configurePluginsAndTheme()
        writeFile("cake6/plugins/MyTheme/webroot/css/movie.css", "")
        assertSameElements(
            targetPaths("cake6/templates/Movie/artist.php", "\$this->Html->css('<caret>movie');"),
            "webroot/css/movie.css", "plugins/MyTheme/webroot/css/movie.css"
        )
    }

    fun `test call on a helper other than Html`() {
        assertEquals(listOf("webroot/css/movie.css"),
            targetPaths("cake6/templates/Movie/artist.php", "\$this->MyHtml->css('<caret>movie');"))
    }

    fun `test goto declaration on an interpolated css name gives no targets`() {
        writeFile("cake6/webroot/css/movie\$x.css", "")
        configure(template("Movie/artist", "\$this->Html->css(\"mo<caret>vie\$x\");"))
        assertNoGotoTargets<AssetGotoDeclarationHandler>()
    }
}
