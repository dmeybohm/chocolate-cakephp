package com.daveme.chocolateCakePHP.test.cake4

import com.daveme.chocolateCakePHP.view.asset.AssetGotoDeclarationHandler

class AssetGotoDeclarationTest : Cake4BaseTestCase() {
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
            "cake4/templates/Movie/artist.php",
            "cake4/webroot/css/movie.css",
            "cake4/webroot/js/movie.js",
            "cake4/webroot/img/pluginIcon.svg",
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
        writeFile("cake4/webroot/css/movie\$x.css", "")
        configure(template("Movie/artist", "\$this->Html->css(\"mo<caret>vie\$x\");"))
        assertNoGotoTargets<AssetGotoDeclarationHandler>()
    }
}
