package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.CakeThreePluginConfig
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

class ViewFileLineMarkerTest : Cake3BaseTestCase() {

    private val blog = "cake3/plugins/Blog/src/Template"

    override fun setUpTestFiles() {
        configurePlugin(CakeThreePluginConfig(pluginName = "Blog", namespace = "\\Blog", pluginPath = "plugins/Blog"))
        myFixture.configureByFiles("cake3/src/Controller/AppController.php")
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
            .mapNotNull { (it.element as? PsiFile)?.virtualFile?.path?.substringAfter("/src/cake3/") }
            .toSet()

    // The create popup's entries, as label and path:
    private fun creates(marker: LineMarkerInfo<*>): List<Pair<String, String>> {
        val paths = (marker.navigationHandler as NavigateToViewPopupHandler).allViewPaths
        return (paths.defaultViewPaths + paths.otherViewPaths).map { it.label to it.fullPath.substringAfter("cake3/") }
    }

    private fun blogController(name: String = "Articles", action: String = "index") =
        controller(name, members = "public function $action() {}", namespace = "Blog\\Controller",
            directory = "cake3/plugins/Blog/src/Controller")

    fun `test an existing element gets the cake icon targeting it`() {
        template("Element/sidebar")
        val file = template("Movie/index", "echo \$this->element('sidebar');")
        val marker = marker(file, "element")
        assertEquals(CakeIcons.LOGO_PNG.toString(), marker.icon.toString())
        assertEquals(setOf("src/Template/Element/sidebar.ctp"), targets(marker))
    }

    fun `test an element in the framework's templates gets the cake icon`() {
        val file = template("Movie/index", "echo \$this->element('plugin_class_error');")
        val marker = marker(file, "element")
        assertEquals(CakeIcons.LOGO_PNG.toString(), marker.icon.toString())
        assertTrue(targets(marker).single().endsWith("/src/Template/Element/plugin_class_error.ctp"))
    }

    fun `test an element under the routing prefix gets the cake icon targeting it`() {
        template("Admin/Element/box")
        template("Element/box")
        val file = template("Admin/Widgets/index", "echo \$this->element('box');")
        assertEquals(
            setOf("src/Template/Admin/Element/box.ctp", "src/Template/Element/box.ctp"),
            targets(marker(file, "element"))
        )
    }

    fun `test an element in an element is found under the outer prefix of its nested prefix controller`() {
        controller("Widgets", members = "public function index() {}", namespace = "App\\Controller\\Admin\\Reports",
            directory = "$controllerDirectory/Admin/Reports")
        template("Admin/Element/box")
        template("Admin/Reports/Widgets/index", "echo \$this->element('wrapper');")
        val file = template("Element/wrapper", "echo \$this->element('box');")
        val marker = marker(file, "element")
        assertEquals(CakeIcons.LOGO_PNG.toString(), marker.icon.toString())
        assertEquals(setOf("src/Template/Admin/Element/box.ctp"), targets(marker))
    }

    fun `test a missing element under a routing prefix offers only the element directory`() {
        val file = template("Admin/Widgets/index", "echo \$this->element('box');")
        assertEquals(listOf("Element/box.ctp" to "src/Template/Element/box.ctp"), creates(marker(file, "element")))
    }

    fun `test a missing element gets the plus offering its path`() {
        val file = template("Movie/index", "echo \$this->element('sidebar');")
        val marker = marker(file, "element")
        assertEquals(AllIcons.Actions.AddFile.toString(), marker.icon.toString())
        assertEmpty(targets(marker))
        assertEquals(listOf("Element/sidebar.ctp" to "src/Template/Element/sidebar.ctp"), creates(marker))
    }

    fun `test a prefixed element targets the plugin's and offers the plugin's path`() {
        template("Element/sidebar", directory = blog)
        val file = template("Movie/index", "echo \$this->element('Blog.sidebar');")
        val marker = marker(file, "element")
        assertEquals(setOf("plugins/Blog/src/Template/Element/sidebar.ctp"), targets(marker))
        assertEquals(listOf("Element/sidebar.ctp" to "plugins/Blog/src/Template/Element/sidebar.ctp"), creates(marker))
    }

    fun `test render in a template targets the template's directory`() {
        template("Movie/other_view")
        val file = template("Movie/index", "echo \$this->render('otherView');")
        assertEquals(setOf("src/Template/Movie/other_view.ctp"), targets(marker(file, "render")))
    }

    fun `test render in a data view template targets the template beside it`() {
        template("Movie/json/other_view")
        template("Movie/other_view")
        val file = template("Movie/json/index", "echo \$this->render('otherView');")
        assertEquals(setOf("src/Template/Movie/json/other_view.ctp"), targets(marker(file, "render")))
    }

    fun `test an unslashed render in an element gets no marker`() {
        val file = template("Element/box", "echo \$this->render('other');")
        assertEmpty(markers(file, "render"))
    }

    fun `test a name that is not a literal gets no marker`() {
        val file = template("Movie/index", "echo \$this->element(\$name);")
        assertEmpty(markers(file, "element"))
    }

    fun `test a ternary gives one marker listing both branches`() {
        template("Element/full")
        val file = template("Movie/index", "echo \$this->element(\$compact ? 'compact' : 'full');")
        val marker = marker(file, "element")
        assertEquals(setOf("src/Template/Element/full.ctp"), targets(marker))
        assertEquals(
            listOf("Element/compact.ctp" to "src/Template/Element/compact.ctp", "Element/full.ctp" to "src/Template/Element/full.ctp"),
            creates(marker)
        )
    }

    // One of the other plugins may be the theme:
    fun `test an unrelated plugin's element is a target when nothing else has it`() {
        template("Element/sidebar", directory = "cake3/vendor/test/test_plugin/src/Template")
        val file = template("Movie/index", "echo \$this->element('sidebar');")
        val targets = targets(marker(file, "element"))
        assertEquals(1, targets.size)
        assertTrue(targets.single().endsWith("test_plugin/src/Template/Element/sidebar.ctp"))
    }

    fun `test an unrelated plugin's element is not a target beside the app's`() {
        template("Element/sidebar", directory = "cake3/vendor/test/test_plugin/src/Template")
        template("Element/sidebar")
        val file = template("Movie/index", "echo \$this->element('sidebar');")
        val targets = targets(marker(file, "element"))
        assertEquals(1, targets.size)
        assertFalse(targets.single().contains("test_plugin"))
    }

    fun `test a missing element in a plugin template its controller renders offers the plugin and the app`() {
        blogController()
        val file = template("Articles/index", "echo \$this->element('sidebar');", directory = blog)
        assertEquals(
            listOf(
                "cake3/plugins/Blog/src/Template/Element/sidebar.ctp" to "plugins/Blog/src/Template/Element/sidebar.ctp",
                "cake3/src/Template/Element/sidebar.ctp" to "src/Template/Element/sidebar.ctp",
            ),
            creates(marker(file, "element"))
        )
    }

    fun `test a missing element in a plugin element only an app controller renders offers the app`() {
        controller("Movie", members = "public function index() {}")
        template("Movie/index", "echo \$this->element('Blog.card');")
        val file = template("Element/card", "echo \$this->element('sidebar');", directory = blog)
        assertEquals(listOf("Element/sidebar.ctp" to "src/Template/Element/sidebar.ctp"), creates(marker(file, "element")))
    }

    fun `test a missing element in an app template a plugin controller falls back to offers that plugin too`() {
        blogController("Movie")
        val file = template("Movie/index", "echo \$this->element('sidebar');")
        assertEquals(
            listOf(
                "cake3/plugins/Blog/src/Template/Element/sidebar.ctp" to "plugins/Blog/src/Template/Element/sidebar.ctp",
                "cake3/src/Template/Element/sidebar.ctp" to "src/Template/Element/sidebar.ctp",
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
        assertEquals(listOf("Element/card.ctp" to "src/Template/Element/card.ctp"), creates(marker(file, "element")))
    }

    fun `test a double-quoted name with no interpolation gets a marker`() {
        template("Element/sidebar")
        val file = template("Movie/index", "echo \$this->element(\"sidebar\");")
        assertEquals(setOf("src/Template/Element/sidebar.ctp"), targets(marker(file, "element")))
    }

    fun `test a name with an escape reads the same in the marker and the index`() {
        val file = template("Movie/index", "echo \$this->element(\"cards\\x2Fcard\");")
        assertEquals(
            listOf("Element/cards\\x2Fcard.ctp" to "src/Template/Element/cards\\x2Fcard.ctp"),
            creates(marker(file, "element"))
        )
        val indexed = ViewFileDataIndexer.map(FileContentImpl.createByFile(file.virtualFile, project))
        assertTrue(indexed.containsKey("Element/cards\\x2Fcard"))
    }
}
