package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.controller.ControllerMethodLineMarker
import com.daveme.chocolateCakePHP.view.navigation.NavigateToViewPopupHandler
import com.daveme.chocolateCakePHP.view.template.CreateViewFileAction
import com.daveme.chocolateCakePHP.view.template.createViewActionPopupFromAllViewPaths
import com.intellij.codeInsight.daemon.LineMarkerInfo
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.Variable

/**
 * The entries a controller's marker offers to create a template with, in the order the popup
 * lists them.
 */
class ControllerMarkerPopupTest : Cake5BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles("cake5/src5/Controller/AppController.php")
        writeFile("$templatesDirectory/.keep", "")
        writeFile("cake5/plugins/Blog/templates/.keep", "")
        configurePlugin(CakeThreeAndLaterPluginConfig(pluginName = "Blog", namespace = "\\Blog", pluginPath = "plugins/Blog"))
    }

    // The marker on the call whose \$this is the [index]th in the method:
    private fun callMarkerAt(file: PsiFile, index: Int): LineMarkerInfo<*> {
        val variable = PsiTreeUtil.findChildrenOfType(file, Variable::class.java).filter { it.name == "this" }[index]
        return calculateLineMarkers(variable.firstChild, ControllerMethodLineMarker::class).single()
    }

    // The title and the destination of each entry, with the paths from the app's directory:
    private fun entries(marker: LineMarkerInfo<*>): List<Pair<String, String>> {
        val handler = marker.navigationHandler as NavigateToViewPopupHandler
        return createViewActionPopupFromAllViewPaths(handler.allViewPaths, handler.useAltLabel).childActionsOrStubs
            .filterIsInstance<CreateViewFileAction>()
            .map { it.templatePresentation.text.replace("cake5/", "") to it.destinationPath.substringAfter("cake5/") }
    }

    private val builder = "\$this->viewBuilder()->setTemplatePath('Gadgets');\n\$this->viewBuilder()->setTemplate('fooBar');"

    fun `test an app controller's action offers its template and its data views`() {
        assertEquals(
            listOf(
                "Create Default" to "templates/Movie/index.php",
                "Create Custom View File" to "templates/Movie/index.php",
                "Create JSON View File" to "templates/Movie/json/index.php",
                "Create XML View File" to "templates/Movie/xml/index.php",
            ),
            entries(methodMarker(controller("Movie", body = "echo 1;")))
        )
    }

    fun `test a plugin controller's action offers each template in the plugin and the app`() {
        assertEquals(
            listOf(
                "Create plugins/Blog/templates/Articles/index.php" to "plugins/Blog/templates/Articles/index.php",
                "Create templates/Articles/index.php" to "templates/Articles/index.php",
                "Create Custom View File" to "plugins/Blog/templates/Articles/index.php",
                "Create JSON View File plugins/Blog/templates/Articles/json/index.php" to "plugins/Blog/templates/Articles/json/index.php",
                "Create JSON View File templates/Articles/json/index.php" to "templates/Articles/json/index.php",
                "Create XML View File plugins/Blog/templates/Articles/xml/index.php" to "plugins/Blog/templates/Articles/xml/index.php",
                "Create XML View File templates/Articles/xml/index.php" to "templates/Articles/xml/index.php",
            ),
            entries(methodMarker(controller("Articles", body = "echo 1;", namespace = "Blog\\Controller", directory = "cake5/plugins/Blog/src/Controller")))
        )
    }

    fun `test an action with a render offers the default and the rendered template`() {
        assertEquals(
            listOf(
                "Create Default" to "templates/Render/index.php",
                "Create otherthing" to "templates/Render/other_thing.php",
                "Create Custom View File" to "templates/Render/index.php",
                "Create JSON View File templates/Render/json/index.php" to "templates/Render/json/index.php",
                "Create JSON View File templates/Render/json/otherthing.php" to "templates/Render/json/other_thing.php",
                "Create XML View File templates/Render/xml/index.php" to "templates/Render/xml/index.php",
                "Create XML View File templates/Render/xml/otherthing.php" to "templates/Render/xml/other_thing.php",
            ),
            entries(methodMarker(controller("Render", body = "\$this->render('otherThing');")))
        )
    }

    fun `test a render call offers the rendered template and its data views`() {
        assertEquals(
            listOf(
                "Create otherthing" to "templates/Render/other_thing.php",
                "Create Custom View File" to "templates/Render/other_thing.php",
                "Create JSON View File" to "templates/Render/json/other_thing.php",
                "Create XML View File" to "templates/Render/xml/other_thing.php",
            ),
            entries(callMarker(controller("Render", body = "\$this->render('otherThing');")))
        )
    }

    fun `test an action with setTemplate under a template path offers each path`() {
        assertEquals(
            listOf(
                "Create Default" to "templates/Builder/index.php",
                "Create /Gadgets/foobar" to "templates/Gadgets/foo_bar.php",
                "Create foobar" to "templates/Builder/foo_bar.php",
                "Create /Gadgets/index" to "templates/Gadgets/index.php",
                "Create Custom View File" to "templates/Builder/index.php",
                "Create JSON View File templates/Builder/json/index.php" to "templates/Builder/json/index.php",
                "Create JSON View File templates/Gadgets/json/foobar.php" to "templates/Gadgets/json/foo_bar.php",
                "Create JSON View File templates/Builder/json/foobar.php" to "templates/Builder/json/foo_bar.php",
                "Create JSON View File templates/Gadgets/json/index.php" to "templates/Gadgets/json/index.php",
                "Create XML View File templates/Builder/xml/index.php" to "templates/Builder/xml/index.php",
                "Create XML View File templates/Gadgets/xml/foobar.php" to "templates/Gadgets/xml/foo_bar.php",
                "Create XML View File templates/Builder/xml/foobar.php" to "templates/Builder/xml/foo_bar.php",
                "Create XML View File templates/Gadgets/xml/index.php" to "templates/Gadgets/xml/index.php",
            ),
            entries(methodMarker(controller("Builder", body = builder)))
        )
    }

    fun `test a setTemplate call under a template path offers each path`() {
        assertEquals(
            listOf(
                "Create /Gadgets/foobar" to "templates/Gadgets/foo_bar.php",
                "Create foobar" to "templates/Builder/foo_bar.php",
                "Create Custom View File" to "templates/Gadgets/foo_bar.php",
                "Create JSON View File templates/Gadgets/json/foobar.php" to "templates/Gadgets/json/foo_bar.php",
                "Create JSON View File templates/Builder/json/foobar.php" to "templates/Builder/json/foo_bar.php",
                "Create XML View File templates/Gadgets/xml/foobar.php" to "templates/Gadgets/xml/foo_bar.php",
                "Create XML View File templates/Builder/xml/foobar.php" to "templates/Builder/xml/foo_bar.php",
            ),
            entries(callMarkerAt(controller("Builder", body = builder), 1))
        )
    }

    fun `test an action with two names offers both`() {
        assertEquals(
            listOf(
                "Create Default" to "templates/Two/index.php",
                "Create wide" to "templates/Two/wide.php",
                "Create narrow" to "templates/Two/narrow.php",
                "Create Custom View File" to "templates/Two/index.php",
                "Create JSON View File templates/Two/json/index.php" to "templates/Two/json/index.php",
                "Create JSON View File templates/Two/json/wide.php" to "templates/Two/json/wide.php",
                "Create JSON View File templates/Two/json/narrow.php" to "templates/Two/json/narrow.php",
                "Create XML View File templates/Two/xml/index.php" to "templates/Two/xml/index.php",
                "Create XML View File templates/Two/xml/wide.php" to "templates/Two/xml/wide.php",
                "Create XML View File templates/Two/xml/narrow.php" to "templates/Two/xml/narrow.php",
            ),
            entries(methodMarker(controller("Two", body = "\$this->render(\$wide ? 'wide' : 'narrow');")))
        )
    }

    fun `test a render call with two names offers both`() {
        assertEquals(
            listOf(
                "Create wide" to "templates/Two/wide.php",
                "Create narrow" to "templates/Two/narrow.php",
                "Create Custom View File" to "templates/Two/wide.php",
                "Create JSON View File templates/Two/json/wide.php" to "templates/Two/json/wide.php",
                "Create JSON View File templates/Two/json/narrow.php" to "templates/Two/json/narrow.php",
                "Create XML View File templates/Two/xml/wide.php" to "templates/Two/xml/wide.php",
                "Create XML View File templates/Two/xml/narrow.php" to "templates/Two/xml/narrow.php",
            ),
            entries(callMarker(controller("Two", body = "\$this->render(\$wide ? 'wide' : 'narrow');")))
        )
    }

    fun `test a plugin action with a render offers each template in the plugin and the app`() {
        assertEquals(
            listOf(
                "Create plugins/Blog/templates/Posts/index.php" to "plugins/Blog/templates/Posts/index.php",
                "Create templates/Posts/index.php" to "templates/Posts/index.php",
                "Create plugins/Blog/templates/Posts/otherthing.php" to "plugins/Blog/templates/Posts/other_thing.php",
                "Create templates/Posts/otherthing.php" to "templates/Posts/other_thing.php",
                "Create Custom View File" to "plugins/Blog/templates/Posts/index.php",
                "Create JSON View File plugins/Blog/templates/Posts/json/index.php" to "plugins/Blog/templates/Posts/json/index.php",
                "Create JSON View File templates/Posts/json/index.php" to "templates/Posts/json/index.php",
                "Create JSON View File plugins/Blog/templates/Posts/json/otherthing.php" to "plugins/Blog/templates/Posts/json/other_thing.php",
                "Create JSON View File templates/Posts/json/otherthing.php" to "templates/Posts/json/other_thing.php",
                "Create XML View File plugins/Blog/templates/Posts/xml/index.php" to "plugins/Blog/templates/Posts/xml/index.php",
                "Create XML View File templates/Posts/xml/index.php" to "templates/Posts/xml/index.php",
                "Create XML View File plugins/Blog/templates/Posts/xml/otherthing.php" to "plugins/Blog/templates/Posts/xml/other_thing.php",
                "Create XML View File templates/Posts/xml/otherthing.php" to "templates/Posts/xml/other_thing.php",
            ),
            entries(methodMarker(controller("Posts", body = "\$this->render('otherThing');", namespace = "Blog\\Controller", directory = "cake5/plugins/Blog/src/Controller")))
        )
    }

    fun `test a render call in a plugin controller offers the plugin and the app`() {
        assertEquals(
            listOf(
                "Create plugins/Blog/templates/Posts/otherthing.php" to "plugins/Blog/templates/Posts/other_thing.php",
                "Create templates/Posts/otherthing.php" to "templates/Posts/other_thing.php",
                "Create Custom View File" to "plugins/Blog/templates/Posts/other_thing.php",
                "Create JSON View File plugins/Blog/templates/Posts/json/otherthing.php" to "plugins/Blog/templates/Posts/json/other_thing.php",
                "Create JSON View File templates/Posts/json/otherthing.php" to "templates/Posts/json/other_thing.php",
                "Create XML View File plugins/Blog/templates/Posts/xml/otherthing.php" to "plugins/Blog/templates/Posts/xml/other_thing.php",
                "Create XML View File templates/Posts/xml/otherthing.php" to "templates/Posts/xml/other_thing.php",
            ),
            entries(callMarker(controller("Posts", body = "\$this->render('otherThing');", namespace = "Blog\\Controller", directory = "cake5/plugins/Blog/src/Controller")))
        )
    }
}
