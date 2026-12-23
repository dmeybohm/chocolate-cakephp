package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.view.asset.AssetToUsagesGotoRelatedProvider

class AssetToUsagesGotoRelatedTest : Cake2BaseTestCase() {

    override fun setUpTestFiles() {
    }

    private fun usagesOf(asset: String): List<Pair<String, String?>> =
        relatedPaths(AssetToUsagesGotoRelatedProvider(), writeFile("cake2/app/webroot/$asset", ""))

    fun `test users are grouped into views elements and layouts`() {
        template("Movie/index", "echo \$this->Html->css('movie');")
        template("Elements/header", "echo \$this->Html->css('movie');")
        template("Layouts/default", "echo \$this->Html->css(array('movie'));")

        assertSameElements(
            usagesOf("css/movie.css"),
            "Views" to "app/View/Movie/index.ctp",
            "Elements" to "app/View/Elements/header.ctp",
            "Layouts" to "app/View/Layouts/default.ctp",
        )
    }

    fun `test webroot file outside the asset directories lists its image users`() {
        template("Movie/index", "echo \$this->Html->image('/files/manual.pdf');")

        assertEquals(listOf("Views" to "app/View/Movie/index.ctp"), usagesOf("files/manual.pdf"))
    }

    fun `test file with no users has no items`() {
        assertEmpty(usagesOf("js/movie.js"))
    }
}
