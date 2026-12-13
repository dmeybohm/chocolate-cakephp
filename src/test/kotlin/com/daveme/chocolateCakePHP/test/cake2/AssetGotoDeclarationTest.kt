package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.view.AssetGotoDeclarationHandler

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
}
