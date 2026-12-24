package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.core.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.core.ThemeConfig
import com.daveme.chocolateCakePHP.view.asset.AssetGotoDeclarationHandler

class AssetGotoDeclarationTest : Cake2BaseTestCase() {
    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake2/app/Controller/AppController.php",
            "cake2/app/Controller/MovieController.php",
            "cake2/app/Controller/Component/MovieMetadataComponent.php",
            "cake2/app/View/Helper/MovieFormatterHelper.php",
            "cake2/app/View/Helper/ArtistFormatterHelper.php",
            "cake2/app/View/AppView.php",
            "cake2/app/View/Movie/artist.ctp",
            "cake2/app/webroot/css/movie.css",
            "cake2/app/webroot/js/movie.js",
            "cake2/app/webroot/img/pluginIcon.svg",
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

    fun `test goto declaration on an interpolated css name gives no targets`() {
        writeFile("cake2/app/webroot/css/movie\$x.css", "")
        configure(template("Movie/artist", "\$this->Html->css(\"mo<caret>vie\$x\");"))
        assertNoGotoTargets<AssetGotoDeclarationHandler>()
    }

    private fun targetsIn(call: String, directory: String = templatesDirectory): List<String> {
        configure(template("Movie/artist", call, directory))
        return gotoPaths<AssetGotoDeclarationHandler>()
    }

    fun `test name with its extension already present`() {
        assertEquals(listOf("app/webroot/css/movie.css"), targetsIn("\$this->Html->css('<caret>movie.css');"))
    }

    fun `test query string is not part of the file name`() {
        assertEquals(listOf("app/webroot/css/movie.css"), targetsIn("\$this->Html->css('<caret>movie.css?v=1');"))
        assertEquals(listOf("app/webroot/img/pluginIcon.svg"), targetsIn("\$this->Html->image('<caret>pluginIcon.svg?v=1');"))
    }

    fun `test query string stops the extension being added`() {
        assertEmpty(targetsIn("\$this->Html->css('<caret>movie?v=1');"))
    }

    fun `test leading slash is relative to the webroot`() {
        writeFile("cake2/app/webroot/vendor/x.css", "")
        assertEquals(listOf("app/webroot/vendor/x.css"), targetsIn("\$this->Html->css('<caret>/vendor/x');"))
    }

    fun `test external url resolves to nothing`() {
        assertEmpty(targetsIn("\$this->Html->css('<caret>https://example.com/movie');"))
        assertEmpty(targetsIn("\$this->Html->css('<caret>//example.com/movie');"))
    }

    fun `test unprefixed name in a plugin view is the app asset`() {
        configurePlugin(CakeTwoPluginConfig(pluginName = "Blog", pluginPath = "app/Plugin/Blog"))
        writeFile("cake2/app/Plugin/Blog/webroot/css/movie.css", "")
        assertEquals(
            listOf("app/webroot/css/movie.css"),
            targetsIn("\$this->Html->css('<caret>movie');", directory = "cake2/app/Plugin/Blog/View")
        )
    }

    fun `test name a theme shadows offers both files`() {
        updateSettings { themeConfigs = listOf(ThemeConfig(pluginPath = "app/View/Themed/MyTheme")) }
        writeFile("cake2/app/View/Themed/MyTheme/webroot/css/movie.css", "")
        assertSameElements(
            targetsIn("\$this->Html->css('<caret>movie');"),
            "app/webroot/css/movie.css", "app/View/Themed/MyTheme/webroot/css/movie.css"
        )
    }

    fun `test call on a helper other than Html`() {
        assertEquals(listOf("app/webroot/css/movie.css"), targetsIn("\$this->MyHtml->css('<caret>movie');"))
    }
}
