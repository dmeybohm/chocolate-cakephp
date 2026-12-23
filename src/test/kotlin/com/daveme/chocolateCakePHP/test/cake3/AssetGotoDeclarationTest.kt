package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.view.asset.AssetGotoDeclarationHandler

class AssetGotoDeclarationTest : Cake3BaseTestCase() {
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
            "cake3/src/Template/Movie/artist.ctp",
            "cake3/webroot/css/movie.css",
            "cake3/webroot/js/movie.js",
            "cake3/webroot/img/pluginIcon.svg",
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
        writeFile("cake3/webroot/css/movie\$x.css", "")
        configure(template("Movie/artist", "\$this->Html->css(\"mo<caret>vie\$x\");"))
        assertNoGotoTargets<AssetGotoDeclarationHandler>()
    }
}
