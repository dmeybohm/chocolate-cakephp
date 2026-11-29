package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.routing.usesCakeTwoRouteRules
import com.daveme.chocolateCakePHP.test.BaseTestCase
import com.daveme.chocolateCakePHP.test.configureByFilePathAndText

class BothVersionsRouteTargetTest : BaseTestCase() {

    override val cakeMajorVersion = 2

    private val settings get() = Settings.getInstance(myFixture.project)

    override fun setUp() {
        super.setUp()
        val state = Settings.getDefaults(myFixture.project).state.copy()
        state.cake2ForceEnabled = true
        state.cake3ForceEnabled = true
        state.cakeMajorVersion = 5
        state.cake2AppDirectory = "app"
        state.appDirectory = "src"
        state.appNamespace = "\\App"
        state.composerJsonPath = "cake2/composer.json"
        settings.loadState(state)
        myFixture.copyFileToProject("cake2/composer.json")
        myFixture.configureByFiles(
            "cake2/app/Config/core.php",
            "cake2/app/Controller/AppController.php",
            "cake2/app/Controller/ArticlesController.php",
        )
        myFixture.addFileToProject("cake2/vendor/cakephp/cakephp/src/Controller/Controller.php", """
            <?php
            namespace Cake\Controller;
            class Controller {}
        """.trimIndent())
        myFixture.addFileToProject("cake2/src/Controller/WidgetsController.php", """
            <?php
            namespace App\Controller;
            class WidgetsController extends \Cake\Controller\Controller {
                public function index() {}
            }
        """.trimIndent())
        myFixture.addFileToProject("cake2/plugins/Blog/Controller/PostsController.php", """
            <?php
            class PostsController extends AppController {
                public function index() {}
            }
        """.trimIndent())
        myFixture.addFileToProject("cake2/plugins/Shop/src/Controller/OrdersController.php", """
            <?php
            namespace Shop\Controller;
            class OrdersController extends \Cake\Controller\Controller {
                public function index() {}
            }
        """.trimIndent())
    }

    private fun rulesOf(path: String): Boolean {
        val file = myFixture.addFileToProject(path, "<?php\n").virtualFile
        return usesCakeTwoRouteRules(settings, file)
    }

    private fun complete(path: String, body: String): List<String>? {
        myFixture.configureByFilePathAndText(path, "<?php\n$body")
        myFixture.completeBasic()
        return myFixture.lookupElementStrings
    }

    fun `test a routes file in the CakePHP 2 app offers only the CakePHP 2 controllers`() {
        myFixture.addFileToProject("cake2/app/Config/routes.php", "<?php\n")
        val result = complete("cake2/app/Config/routes.php", """Router::connect('/x', array('controller' => '<caret>'));""")
        assertNotNull(result)
        assertContainsElements(result!!, "articles")
        assertDoesntContain(result, "Widgets", "widgets", "Orders", "orders")
    }

    fun `test a routes file outside the CakePHP 2 app gets the CakePHP 3+ rules`() {
        myFixture.addFileToProject("cake2/config/routes.php", "<?php\n")
        val result = complete("cake2/config/routes.php", """
            use Cake\Routing\RouteBuilder;
            return static function (RouteBuilder ${'$'}routes): void {
                ${'$'}routes->connect('/x', ['controller' => '<caret>']);
            };
        """.trimIndent())
        assertNotNull(result)
        assertContainsElements(result!!, "Widgets")
        assertDoesntContain(result, "articles", "Articles")
    }

    fun `test an unconfigured plugin beside the app gets the CakePHP 2 rules`() {
        assertTrue(rulesOf("cake2/plugins/Blog/View/Posts/index.ctp"))
        val result = complete("cake2/plugins/Blog/Controller/PostsController.php", """
            class PostsController extends AppController {
                public function index() {}
                public function add() { ${'$'}this->redirect(array('action' => '<caret>')); }
            }
        """.trimIndent())
        assertSameElements(result!!, "index", "add")
    }

    fun `test a plugin with a src directory beside the app gets the CakePHP 3+ rules`() {
        assertFalse(rulesOf("cake2/plugins/Shop/src/Controller/CartsController.php"))
    }

    fun `test a configured CakePHP 2 plugin with a src directory gets the CakePHP 2 rules`() {
        val state = settings.state.copy()
        state.pluginConfigs = listOf(CakeTwoPluginConfig(pluginName = "Shop", pluginPath = "plugins/Shop"))
        settings.loadState(state)
        assertTrue(rulesOf("cake2/plugins/Shop/Controller/CartsController.php"))
    }

    fun `test a directory named like the app elsewhere gets no CakePHP 2 rules`() {
        assertFalse(rulesOf("cake2/examples/app/Controller/ExamplesController.php"))
    }
}
