package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.controller.CreateViewFileAction
import com.daveme.chocolateCakePHP.controller.NavigateToViewPopupHandler
import com.daveme.chocolateCakePHP.createViewActionPopupFromAllViewPaths
import com.daveme.chocolateCakePHP.view.ViewFileLineMarker
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.LoggedErrorProcessor
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.Variable

/**
 * The create actions of view calls in an app whose root is the project directory.
 */
class RootLevelViewFileLineMarkerTest : Cake5BaseTestCase() {

    override val controllerDirectory = "src5/Controller"
    override val templatesDirectory = "templates"

    private val blog = "plugins/Blog/templates"

    override fun setUpTestFiles() {
        updateSettings {
            composerJsonPath = "composer.json"
        }
        myFixture.copyFileToProject("cake5/composer.json", "composer.json")
        myFixture.copyFileToProject("cake5/src5/Controller/AppController.php", "src5/Controller/AppController.php")
    }

    private fun createActions(file: PsiFile, methodName: String): List<CreateViewFileAction> {
        val call = PsiTreeUtil.findChildrenOfType(file, MethodReference::class.java).first { it.name == methodName }
        val marker = calculateLineMarkers((call.classReference as Variable).firstChild, ViewFileLineMarker::class).single()
        val handler = marker.navigationHandler as NavigateToViewPopupHandler
        return createViewActionPopupFromAllViewPaths(handler.allViewPaths, handler.useAltLabel)
            .childActionsOrStubs
            .filterIsInstance<CreateViewFileAction>()
    }

    // The PHP plugin is on the test classpath twice, so loading a file template logs an error:
    private fun ignoringDuplicateBundledTemplates(block: () -> Unit) {
        val processor = object : LoggedErrorProcessor() {
            override fun processError(category: String, message: String, details: Array<String>, t: Throwable?):
                Set<Action> =
                if (message.startsWith("Duplicate bundled template")) Action.NONE
                else super.processError(category, message, details, t)
        }
        LoggedErrorProcessor.executeWith<Throwable>(processor) { block() }
    }

    // The create popup's entries, as title and path:
    private fun creates(file: PsiFile, methodName: String): List<Pair<String, String>> =
        createActions(file, methodName).map { it.title to it.destinationPath }

    fun `test a missing element only the app can hold is labelled with its path under the templates directory`() {
        controller("Movie", members = "public function index() {}")
        val file = template("Movie/index", "echo \$this->element('box');")
        assertEquals(
            listOf(
                "Create element/box.php" to "templates/element/box.php",
                "Create Custom View File" to "templates/element/box.php",
            ),
            creates(file, "element")
        )
    }

    fun `test a missing element the plugin or the app can hold is labelled with project-relative paths`() {
        controller("Articles", members = "public function index() {}", namespace = "Blog\\Controller",
            directory = "plugins/Blog/src5/Controller")
        val file = template("Articles/index", "echo \$this->element('box');", directory = blog)
        assertEquals(
            listOf(
                "Create plugins/Blog/templates/element/box.php" to "plugins/Blog/templates/element/box.php",
                "Create templates/element/box.php" to "templates/element/box.php",
                "Create Custom View File" to "plugins/Blog/templates/element/box.php",
            ),
            creates(file, "element")
        )
    }

    fun `test the create actions of a missing element the plugin or the app can hold create the file at their paths`() {
        controller("Articles", members = "public function index() {}", namespace = "Blog\\Controller",
            directory = "plugins/Blog/src5/Controller")
        val file = template("Articles/index", "echo \$this->element('box');", directory = blog)
        myFixture.configureFromExistingVirtualFile(file.virtualFile)
        val actions = createActions(file, "element").filter { !it.allowEdit }
        ignoringDuplicateBundledTemplates {
            actions.forEach { myFixture.testAction(it) }
        }

        assertNotNull(myFixture.findFileInTempDir("plugins/Blog/templates/element/box.php"))
        assertNotNull(myFixture.findFileInTempDir("templates/element/box.php"))
    }
}
