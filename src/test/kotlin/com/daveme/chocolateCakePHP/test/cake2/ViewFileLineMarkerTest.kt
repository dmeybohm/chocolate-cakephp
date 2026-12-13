package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.cake.CakeIcons
import com.daveme.chocolateCakePHP.controller.ControllerMethodLineMarker
import com.daveme.chocolateCakePHP.controller.NavigateToViewPopupHandler
import com.daveme.chocolateCakePHP.view.ViewFileLineMarker
import com.daveme.chocolateCakePHP.view.viewfileindex.ViewFileDataIndexer
import com.intellij.codeInsight.daemon.LineMarkerInfo
import com.intellij.icons.AllIcons
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.indexing.FileContentImpl
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.Variable

class ViewFileLineMarkerTest : Cake2BaseTestCase() {

    private val blog = "cake2/app/Plugin/Blog/View"

    override fun setUpTestFiles() {
        configurePlugin(CakeTwoPluginConfig(pluginName = "Blog", pluginPath = "app/Plugin/Blog"))
        myFixture.configureByFiles("cake2/app/Controller/AppController.php")
    }

    private fun thisOf(file: PsiFile, methodName: String): PsiElement {
        val call = PsiTreeUtil.findChildrenOfType(file, MethodReference::class.java).first { it.name == methodName }
        return (call.classReference as Variable).firstChild
    }

    private fun markers(file: PsiFile, methodName: String): List<LineMarkerInfo<*>> =
        calculateLineMarkers(thisOf(file, methodName), ViewFileLineMarker::class)

    private fun marker(file: PsiFile, methodName: String): LineMarkerInfo<*> =
        markers(file, methodName).single()

    private fun targets(marker: LineMarkerInfo<*>): Set<String> =
        gotoRelatedItems(marker)
            .mapNotNull { (it.element as? PsiFile)?.virtualFile?.path?.substringAfter("/src/cake2/") }
            .toSet()

    // The create popup's entries, as label and path:
    private fun creates(marker: LineMarkerInfo<*>): List<Pair<String, String>> {
        val paths = (marker.navigationHandler as NavigateToViewPopupHandler).allViewPaths
        return (paths.defaultViewPaths + paths.otherViewPaths).map { it.label to it.fullPath.substringAfter("cake2/") }
    }

    private fun blogController(name: String = "Articles", action: String = "index") =
        controller(name, members = "public function $action() {}", namespace = null,
            directory = "cake2/app/Plugin/Blog/Controller")

    fun `test an existing element gets the cake icon targeting it`() {
        template("Elements/sidebar")
        val file = template("Movie/index", "echo \$this->element('sidebar');")
        val marker = marker(file, "element")
        assertEquals(CakeIcons.LOGO_PNG.toString(), marker.icon.toString())
        assertEquals(setOf("app/View/Elements/sidebar.ctp"), targets(marker))
    }

    fun `test an element in the framework's templates gets the cake icon`() {
        val file = template("Layouts/default", "echo \$this->element('sql_dump');")
        val marker = marker(file, "element")
        assertEquals(CakeIcons.LOGO_PNG.toString(), marker.icon.toString())
        assertTrue(targets(marker).single().endsWith("/lib/Cake/View/Elements/sql_dump.ctp"))
    }

    fun `test a missing element gets the plus offering its path`() {
        val file = template("Movie/index", "echo \$this->element('sidebar');")
        val marker = marker(file, "element")
        assertEquals(AllIcons.Actions.AddFile.toString(), marker.icon.toString())
        assertEmpty(targets(marker))
        assertEquals(listOf("Elements/sidebar.ctp" to "app/View/Elements/sidebar.ctp"), creates(marker))
    }

    fun `test a prefixed element targets the plugin's and offers the plugin's path`() {
        template("Elements/sidebar", directory = blog)
        val file = template("Movie/index", "echo \$this->element('Blog.sidebar');")
        val marker = marker(file, "element")
        assertEquals(setOf("app/Plugin/Blog/View/Elements/sidebar.ctp"), targets(marker))
        assertEquals(listOf("Elements/sidebar.ctp" to "app/Plugin/Blog/View/Elements/sidebar.ctp"), creates(marker))
    }

    fun `test render in a template targets the template's directory`() {
        template("Movie/other_view")
        val file = template("Movie/index", "echo \$this->render('otherView');")
        assertEquals(setOf("app/View/Movie/other_view.ctp"), targets(marker(file, "render")))
    }

    fun `test render in a data view template targets the template beside it`() {
        template("Movie/json/other_view")
        template("Movie/other_view")
        val file = template("Movie/json/index", "echo \$this->render('other_view');")
        assertEquals(setOf("app/View/Movie/json/other_view.ctp"), targets(marker(file, "render")))
    }

    fun `test an unslashed render in an element gets no marker`() {
        val file = template("Elements/box", "echo \$this->render('other');")
        assertEmpty(markers(file, "render"))
    }

    fun `test a name that is not a literal gets no marker`() {
        val file = template("Movie/index", "echo \$this->element(\$name);")
        assertEmpty(markers(file, "element"))
    }

    fun `test a ternary gives one marker listing both branches`() {
        template("Elements/full")
        val file = template("Movie/index", "echo \$this->element(\$compact ? 'compact' : 'full');")
        val marker = marker(file, "element")
        assertEquals(setOf("app/View/Elements/full.ctp"), targets(marker))
        assertEquals(
            listOf("Elements/compact.ctp" to "app/View/Elements/compact.ctp", "Elements/full.ctp" to "app/View/Elements/full.ctp"),
            creates(marker)
        )
    }

    fun `test an unrelated plugin's element is not a target`() {
        template("Elements/sidebar", directory = "cake2/app/Plugin/Blog/View")
        val file = template("Movie/index", "echo \$this->element('sidebar');")
        val marker = marker(file, "element")
        assertEquals(AllIcons.Actions.AddFile.toString(), marker.icon.toString())
    }

    fun `test a missing element in a plugin template its controller renders offers the plugin and the app`() {
        blogController()
        val file = template("Articles/index", "echo \$this->element('sidebar');", directory = blog)
        assertEquals(
            listOf(
                "cake2/app/Plugin/Blog/View/Elements/sidebar.ctp" to "app/Plugin/Blog/View/Elements/sidebar.ctp",
                "cake2/app/View/Elements/sidebar.ctp" to "app/View/Elements/sidebar.ctp",
            ),
            creates(marker(file, "element"))
        )
    }

    fun `test a missing element in a plugin element only an app controller renders offers the app`() {
        controller("Movie", members = "public function index() {}")
        template("Movie/index", "echo \$this->element('Blog.card');")
        val file = template("Elements/card", "echo \$this->element('sidebar');", directory = blog)
        assertEquals(listOf("Elements/sidebar.ctp" to "app/View/Elements/sidebar.ctp"), creates(marker(file, "element")))
    }

    fun `test a missing element in an app template a plugin controller falls back to offers that plugin too`() {
        blogController("Movie")
        val file = template("Movie/index", "echo \$this->element('sidebar');")
        assertEquals(
            listOf(
                "cake2/app/Plugin/Blog/View/Elements/sidebar.ctp" to "app/Plugin/Blog/View/Elements/sidebar.ctp",
                "cake2/app/View/Elements/sidebar.ctp" to "app/View/Elements/sidebar.ctp",
            ),
            creates(marker(file, "element"))
        )
    }

    fun `test a controller render gets only the controller marker`() {
        template("Movie/other")
        val file = controller("Movie", body = "\$this->render('other');")
        configure(file)
        assertEmpty(markers(myFixture.file, "render"))
        assertEquals(1, calculateLineMarkers(thisOf(myFixture.file, "render"), ControllerMethodLineMarker::class).size)
    }

    fun `test an interpolated element name gets no marker`() {
        val file = template("Movie/index", "echo \$this->element(\"cards/\$type\");")
        assertEmpty(markers(file, "element"))
    }

    fun `test an interpolated render name in a template gets no marker`() {
        val file = template("Movie/index", "echo \$this->render(\"report_\$type\");")
        assertEmpty(markers(file, "render"))
    }

    fun `test a ternary with an interpolated branch marks the other branch`() {
        val file = template("Movie/index", "echo \$this->element(\$wide ? \"cards/\$type\" : 'card');")
        assertEquals(listOf("Elements/card.ctp" to "app/View/Elements/card.ctp"), creates(marker(file, "element")))
    }

    fun `test a double-quoted name with no interpolation gets a marker`() {
        template("Elements/sidebar")
        val file = template("Movie/index", "echo \$this->element(\"sidebar\");")
        assertEquals(setOf("app/View/Elements/sidebar.ctp"), targets(marker(file, "element")))
    }

    fun `test a name with an escape reads the same in the marker and the index`() {
        val file = template("Movie/index", "echo \$this->element(\"cards\\x2Fcard\");")
        assertEquals(
            listOf("Elements/cards\\x2Fcard.ctp" to "app/View/Elements/cards\\x2Fcard.ctp"),
            creates(marker(file, "element"))
        )
        val indexed = ViewFileDataIndexer.map(FileContentImpl.createByFile(file.virtualFile, project))
        assertTrue(indexed.containsKey("Elements/cards\\x2Fcard"))
    }
}
