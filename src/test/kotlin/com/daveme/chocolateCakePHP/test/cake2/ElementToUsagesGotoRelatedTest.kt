package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.view.element.ElementToUsagesGotoRelatedProvider
import com.intellij.psi.PsiFile

class ElementToUsagesGotoRelatedTest : Cake2BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake2/app/Controller/AppController.php")
    }

    private fun usagesOf(file: PsiFile): List<Pair<String, String?>> =
        relatedPaths(ElementToUsagesGotoRelatedProvider(), file.firstChild)

    fun `test element file navigates to view that uses it`() {
        val element = template("Elements/breadcrumb")
        template("Movie/index", "echo \$this->element('breadcrumb');")

        assertEquals(listOf("Views" to "app/View/Movie/index.ctp"), usagesOf(element))
    }

    fun `test element file navigates to another element that uses it`() {
        val element = template("Elements/breadcrumb")
        template("Elements/header", "echo \$this->element('breadcrumb');")

        assertEquals(listOf("Elements" to "app/View/Elements/header.ctp"), usagesOf(element))
    }

    fun `test element used by both views and elements shows both in their groups`() {
        val element = template("Elements/breadcrumb")
        template("Elements/header", "echo \$this->element('breadcrumb');")
        template("Movie/index", "echo \$this->element('breadcrumb');")
        template("Movie/artist", "echo \$this->element('breadcrumb');")

        assertSameElements(
            usagesOf(element),
            "Elements" to "app/View/Elements/header.ctp",
            "Views" to "app/View/Movie/index.ctp",
            "Views" to "app/View/Movie/artist.ctp",
        )
    }

    fun `test element in a subdirectory navigates to view that uses it`() {
        val element = template("Elements/Director/filmography")
        template("Movie/index", "echo \$this->element('Director/filmography', array('count' => 3));")

        assertEquals(listOf("Views" to "app/View/Movie/index.ctp"), usagesOf(element))
    }

    fun `test controller file has no usages`() {
        template("Movie/index", "echo \$this->element('breadcrumb');")

        assertEmpty(usagesOf(controller(body = "\$this->render('index');")))
    }

    fun `test view that is not an element has no usages`() {
        controller(body = "\$this->render('artist');")

        assertEmpty(usagesOf(template("Movie/artist")))
    }
}
