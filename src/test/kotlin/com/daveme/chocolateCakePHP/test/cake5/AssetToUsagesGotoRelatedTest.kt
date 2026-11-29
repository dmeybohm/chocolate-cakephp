package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.view.AssetToUsagesGotoRelatedProvider
import com.intellij.psi.PsiManager
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

class AssetToUsagesGotoRelatedTest : Cake5BaseTestCase() {

    override fun setUpTestFiles() {
    }

    private fun itemsFor(assetPath: String): List<Pair<String, String>> {
        val virtualFile = myFixture.findFileInTempDir("cake5/$assetPath")!!
        val psiFile = PsiManager.getInstance(project).findFile(virtualFile)!!
        return AssetToUsagesGotoRelatedProvider().getItems(psiFile).map { item ->
            val literal = item.element as StringLiteralExpression
            item.group to "${literal.containingFile.name}:${literal.contents}"
        }
    }

    fun `test users are grouped into views elements and layouts`() {
        myFixture.addFileToProject("cake5/templates/Movie/index.php", "<?php \$this->Html->css('movie');")
        myFixture.addFileToProject("cake5/templates/element/header.php", "<?php \$this->Html->css('movie');")
        myFixture.addFileToProject("cake5/templates/layout/default.php", "<?php \$this->Html->css(['movie']);")
        myFixture.copyFileToProject("cake5/webroot/css/movie.css")

        val items = itemsFor("webroot/css/movie.css")
        assertSameElements(items, listOf(
            "Views" to "index.php:movie",
            "Elements" to "header.php:movie",
            "Layouts" to "default.php:movie",
        ))
    }

    fun `test webroot file without the toolbar icon lists its image users`() {
        myFixture.addFileToProject("cake5/webroot/files/manual.pdf", "")
        myFixture.addFileToProject("cake5/templates/Movie/index.php", "<?php \$this->Html->image('/files/manual.pdf');")

        val items = itemsFor("webroot/files/manual.pdf")
        assertEquals(listOf("Views" to "index.php:/files/manual.pdf"), items)
    }

    fun `test file with no users has no items`() {
        myFixture.copyFileToProject("cake5/webroot/js/movie.js")
        assertEmpty(itemsFor("webroot/js/movie.js"))
    }
}
