package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.test.configureByFilePathAndText
import com.intellij.codeInsight.lookup.LookupElementPresentation

class RouteTargetCompletionTest : Cake2BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake2/app/Config/core.php",
            "cake2/app/Controller/AppController.php",
            "cake2/app/Controller/MovieController.php",
            "cake2/app/Controller/ArticlesController.php",
            "cake2/app/Controller/BlogPostsController.php",
            "cake2/app/Plugin/Probe/Controller/ProbeAppController.php",
            "cake2/app/Plugin/Probe/Controller/ArticlesController.php",
            "cake2/app/Plugin/Probe/Controller/ProbeController.php",
            "cake2/app/View/Articles/index.ctp",
            "cake2/app/View/Articles/admin_index.ctp",
            "cake2/app/Plugin/Probe/View/Articles/index.ctp",
        )
    }

    private fun completeRoutes(body: String): List<String>? {
        myFixture.configureByFilePathAndText("cake2/app/Config/routes.php", "<?php\n$body")
        myFixture.completeBasic()
        return myFixture.lookupElementStrings
    }

    private fun completeIn(path: String, body: String): List<String>? {
        myFixture.configureByFilePathAndText(path, "<?php\n$body")
        myFixture.completeBasic()
        return myFixture.lookupElementStrings
    }

    private fun completeInArticlesController(body: String): List<String>? =
        completeIn("cake2/app/Controller/ArticlesController.php", """
            class ArticlesController extends AppController {
                public function index() {}
                public function view(${'$'}id) {}
                public function admin_index() {}
                public function admin_edit(${'$'}id) {}
                $body
            }
        """.trimIndent())

    private fun assertNoCompletions(result: List<String>?) {
        assertTrue("Expected no completions, got $result", result.isNullOrEmpty())
    }

    fun `test controller key in connect offers the app's controllers underscored`() {
        val result = completeRoutes("""Router::connect('/x', array('controller' => '<caret>', 'action' => 'index'));""")
        assertNotNull(result)
        assertContainsElements(result!!, "articles", "blog_posts", "movie")
        assertDoesntContain(result, "app", "probe", "probe_app", "pages", "Articles", "BlogPosts")
    }

    fun `test controller completion shows the class and plugin as type text`() {
        completeRoutes("""Router::connect('/x', array('plugin' => 'probe', 'controller' => '<caret>'));""")
        val element = myFixture.lookupElements!!.first { it.lookupString == "articles" }
        val presentation = LookupElementPresentation()
        element.renderElement(presentation)
        assertEquals("Probe.ArticlesController", presentation.typeText)
    }

    fun `test plugin key offers only the plugin's controllers`() {
        val result = completeRoutes("""Router::connect('/x', array('plugin' => 'probe', 'controller' => '<caret>'));""")
        assertSameElements(result!!, "articles", "probe")
    }

    fun `test camel cased plugin key offers the plugin's controllers`() {
        val result = completeRoutes("""Router::connect('/x', array('plugin' => 'Probe', 'controller' => '<caret>'));""")
        assertSameElements(result!!, "articles", "probe")
    }

    fun `test action key offers the controller's unprefixed actions`() {
        val result = completeRoutes("""Router::connect('/x', array('controller' => 'articles', 'action' => '<caret>'));""")
        assertNotNull(result)
        assertContainsElements(result!!, "index", "view", "view_all")
        assertDoesntContain(result, "admin_index", "admin_edit", "secret", "_hidden", "make", "redirect", "requestAction", "beforeFilter")
    }

    fun `test action key with a camel cased controller key offers the actions`() {
        val result = completeRoutes("""Router::connect('/x', array('controller' => 'BlogPosts', 'action' => '<caret>'));""")
        assertSameElements(result!!, "index", "add")
    }

    fun `test admin flag offers the admin actions without their prefix`() {
        val result = completeRoutes("""Router::connect('/x', array('admin' => true, 'controller' => 'articles', 'action' => '<caret>'));""")
        assertSameElements(result!!, "index", "edit")
    }

    fun `test prefix key offers the admin actions without their prefix`() {
        val result = completeRoutes("""Router::connect('/x', array('prefix' => 'admin', 'controller' => 'articles', 'action' => '<caret>'));""")
        assertSameElements(result!!, "index", "edit")
    }

    fun `test a false admin flag in connect offers the unprefixed actions`() {
        val result = completeRoutes("""Router::connect('/x', array('admin' => false, 'controller' => 'articles', 'action' => '<caret>'));""")
        assertNotNull(result)
        assertContainsElements(result!!, "index", "view")
        assertDoesntContain(result, "admin_index", "edit")
    }

    fun `test plugin key alone resolves the action in the plugin's own controller`() {
        val result = completeRoutes("""Router::connect('/x', array('plugin' => 'probe', 'action' => '<caret>'));""")
        assertSameElements(result!!, "index", "status")
    }

    fun `test prefix key offers the configured prefix and one another route registers`() {
        val result = completeRoutes("""
            Router::connect('/m', array('prefix' => 'manager', 'controller' => 'articles'));
            Router::connect('/x', array('prefix' => '<caret>', 'controller' => 'articles'));
        """.trimIndent())
        assertSameElements(result!!, "admin", "manager")
    }

    private fun prefixesWith(bootstrap: String): List<String>? {
        myFixture.addFileToProject("cake2/app/Config/bootstrap.php", "<?php\n$bootstrap")
        return completeRoutes("""Router::connect('/x', array('prefix' => '<caret>', 'controller' => 'articles'));""")
    }

    fun `test prefix key offers the prefixes written in bootstrap`() {
        val result = prefixesWith("""Configure::write('Routing.prefixes', array('admin', 'manager'));""")
        assertSameElements(result!!, "admin", "manager")
    }

    fun `test prefix key offers the prefixes written under the Routing key`() {
        val result = prefixesWith("""Configure::write('Routing', array('prefixes' => array('manager', 'staff')));""")
        assertSameElements(result!!, "manager", "staff")
    }

    fun `test prefix key offers the prefixes written in an array of keys`() {
        val result = prefixesWith("""
            Configure::write(array('Routing.prefixes' => array('manager', 'extra'), 'debug' => 1));
        """.trimIndent())
        assertSameElements(result!!, "manager", "extra")
    }

    fun `test prefix key offers the prefixes written in an array of keys under the Routing key`() {
        val result = prefixesWith("""
            Configure::write(array('debug' => 1, 'Routing' => array('prefixes' => array('manager', 'staff'))));
        """.trimIndent())
        assertSameElements(result!!, "manager", "staff")
    }

    fun `test prefix key offers a single prefix written as a string`() {
        setRoutingPrefixes("staff")
        val result = prefixesWith("""Configure::write('Routing.prefixes', 'manager');""")
        assertSameElements(result!!, "manager", "staff")
    }

    fun `test prefix key does not offer other configuration written in bootstrap`() {
        val result = prefixesWith("""
            Configure::write('Routing.prefixes', array('admin', 'manager'));
            Configure::write('Routing.other', array('staff'));
            Configure::write('Other', array('prefixes' => array('staff')));
            Configure::write(array('debug' => 1));
        """.trimIndent())
        assertSameElements(result!!, "admin", "manager")
    }

    fun `test a later write replaces the prefixes`() {
        val result = prefixesWith("""
            Configure::write('Routing.prefixes', array('manager', 'staff'));
            Configure::write('Routing.prefixes', array('editor', 'owner'));
        """.trimIndent())
        assertSameElements(result!!, "editor", "owner")
    }

    fun `test a write under a condition adds to the prefixes`() {
        val result = prefixesWith("""
            if (getenv('STAFF')) {
                Configure::write('Routing.prefixes', array('staff'));
            }
        """.trimIndent())
        assertSameElements(result!!, "admin", "staff")
    }

    fun `test the methods of a replaced prefix are unprefixed actions`() {
        myFixture.addFileToProject("cake2/app/Config/bootstrap.php", "<?php\nConfigure::write('Routing.prefixes', array('manager'));")
        val result = completeInArticlesController("""
            public function add() { ${'$'}this->redirect(array('action' => '<caret>')); }
        """)
        assertNotNull(result)
        assertContainsElements(result!!, "index", "admin_index", "admin_edit")
    }

    private fun setRoutingPrefixes(prefixes: String) {
        val settings = Settings.getInstance(myFixture.project)
        settings.loadState(settings.state.copy(cake2RoutingPrefixes = prefixes))
    }

    fun `test prefix key offers the prefixes of the settings`() {
        setRoutingPrefixes("manager, staff,")
        val result = completeRoutes("""Router::connect('/x', array('prefix' => '<caret>', 'controller' => 'articles'));""")
        assertSameElements(result!!, "admin", "manager", "staff")
    }

    fun `test the flag of a prefix of the settings offers its actions without their prefix`() {
        setRoutingPrefixes("staff")
        val result = completeInArticlesController("""
            public function staff_report() {}
            public function staff_tally() {}
            public function add() { ${'$'}this->redirect(array('staff' => true, 'action' => '<caret>')); }
        """)
        assertSameElements(result!!, "report", "tally")
    }

    fun `test the methods of a prefix of the settings are not unprefixed actions`() {
        setRoutingPrefixes("staff")
        val result = completeInArticlesController("""
            public function staff_report() {}
            public function add() { ${'$'}this->redirect(array('action' => '<caret>')); }
        """)
        assertNotNull(result)
        assertContainsElements(result!!, "index", "add")
        assertDoesntContain(result, "staff_report", "report")
    }

    fun `test plugin key offers the plugins underscored`() {
        myFixture.addFileToProject("cake2/app/Plugin/DebugKit/Controller/ToolbarController.php", """
            <?php
            class ToolbarController extends AppController {
                public function index() {}
            }
        """.trimIndent())
        val result = completeRoutes("""Router::connect('/x', array('plugin' => '<caret>'));""")
        assertSameElements(result!!, "probe", "debug_kit")
    }

    fun `test action key with no controller in a controller method offers that controller's actions`() {
        val result = completeInArticlesController("""
            public function add() { ${'$'}this->redirect(array('action' => '<caret>')); }
        """)
        assertNotNull(result)
        assertContainsElements(result!!, "index", "view", "add")
        assertDoesntContain(result, "admin_index", "edit")
    }

    fun `test action key in an admin method offers the admin actions stripped`() {
        val result = completeInArticlesController("""
            public function admin_add() { ${'$'}this->redirect(array('action' => '<caret>')); }
        """)
        assertSameElements(result!!, "index", "edit", "add")
    }

    fun `test a false admin flag in an admin method offers the unprefixed actions`() {
        val result = completeInArticlesController("""
            public function admin_add() { ${'$'}this->redirect(array('admin' => false, 'action' => '<caret>')); }
        """)
        assertNotNull(result)
        assertContainsElements(result!!, "index", "view")
        assertDoesntContain(result, "edit", "admin_index")
    }

    fun `test a null admin flag in an admin method offers the unprefixed actions`() {
        val result = completeInArticlesController("""
            public function admin_add() { ${'$'}this->redirect(array('admin' => null, 'action' => '<caret>')); }
        """)
        assertNotNull(result)
        assertContainsElements(result!!, "index", "view")
        assertDoesntContain(result, "edit", "admin_index")
    }

    fun `test a false plugin key in a plugin controller offers the app's controllers`() {
        val result = completeIn("cake2/app/Plugin/Probe/Controller/ProbeController.php", """
            class ProbeController extends ProbeAppController {
                public function index() { ${'$'}this->redirect(array('plugin' => false, 'controller' => '<caret>')); }
            }
        """.trimIndent())
        assertNotNull(result)
        assertContainsElements(result!!, "articles", "blog_posts")
        assertDoesntContain(result, "probe")
    }

    fun `test controller key in a plugin controller offers the plugin's controllers`() {
        val result = completeIn("cake2/app/Plugin/Probe/Controller/ProbeController.php", """
            class ProbeController extends ProbeAppController {
                public function index() { ${'$'}this->redirect(array('controller' => '<caret>')); }
            }
        """.trimIndent())
        assertSameElements(result!!, "articles", "probe")
    }

    fun `test prefix key in a URL array offers nothing`() {
        val result = completeInArticlesController("""
            public function add() { ${'$'}this->redirect(array('prefix' => '<caret>')); }
        """)
        assertNoCompletions(result)
    }

    fun `test Html link in a view file offers the rendering controller's actions`() {
        val result = completeIn("cake2/app/View/Articles/index.ctp", """echo ${'$'}this->Html->link('x', array('action' => '<caret>'));""")
        assertNotNull(result)
        assertContainsElements(result!!, "index", "view", "view_all")
        assertDoesntContain(result, "admin_index", "publish")
    }

    fun `test Html url in an admin view file offers the admin actions stripped`() {
        val result = completeIn("cake2/app/View/Articles/admin_index.ctp", """echo ${'$'}this->Html->url(array('action' => '<caret>'));""")
        assertSameElements(result!!, "index", "edit")
    }

    fun `test Form postLink in a plugin view offers the plugin controller's actions`() {
        val result = completeIn("cake2/app/Plugin/Probe/View/Articles/index.ctp", """echo ${'$'}this->Form->postLink('x', array('action' => '<caret>'));""")
        assertSameElements(result!!, "index", "publish")
    }

    fun `test Form postButton in a view file offers the controllers`() {
        val result = completeIn("cake2/app/View/Articles/index.ctp", """echo ${'$'}this->Form->postButton('x', array('controller' => '<caret>'));""")
        assertNotNull(result)
        assertContainsElements(result!!, "articles", "blog_posts")
        assertDoesntContain(result, "probe")
    }

    fun `test Form create with a model offers the actions of the model's controller`() {
        val result = completeIn("cake2/app/View/Articles/index.ctp", """echo ${'$'}this->Form->create('BlogPost', array('url' => array('action' => '<caret>')));""")
        assertSameElements(result!!, "index", "add")
    }

    fun `test Form create with false offers the rendering controller's actions`() {
        val result = completeIn("cake2/app/View/Articles/index.ctp", """echo ${'$'}this->Form->create(false, array('url' => array('action' => '<caret>')));""")
        assertNotNull(result)
        assertContainsElements(result!!, "index", "view")
        assertDoesntContain(result, "add")
    }

    fun `test Form create with no model offers the actions of the controller of the first uses model`() {
        myFixture.addFileToProject("cake2/app/View/BlogPosts/index.ctp", "<?php echo 1;")
        val result = completeIn("cake2/app/View/BlogPosts/index.ctp", """echo ${'$'}this->Form->create(array('url' => array('action' => '<caret>')));""")
        assertNotNull(result)
        assertContainsElements(result!!, "index", "view", "view_all")
        assertDoesntContain(result, "add")
    }

    fun `test Form create with a variable model offers no actions without a controller key`() {
        val result = completeIn("cake2/app/View/Articles/index.ctp", """echo ${'$'}this->Form->create(${'$'}model, array('url' => array('action' => '<caret>')));""")
        assertNoCompletions(result)
    }

    fun `test Form create with a variable model offers the actions of the controller key`() {
        val result = completeIn("cake2/app/View/Articles/index.ctp", """echo ${'$'}this->Form->create(${'$'}model, array('url' => array('controller' => 'blog_posts', 'action' => '<caret>')));""")
        assertSameElements(result!!, "index", "add")
    }

    // The default model of WidgetController is Widget, whose controller would be the missing WidgetsController:
    fun `test Form create with null in a controller that uses no models offers the rendering controller's actions`() {
        myFixture.addFileToProject("cake2/app/Controller/WidgetController.php", """
            <?php
            class WidgetController extends AppController {
                public ${'$'}uses = false;
                public function index() {}
                public function tally() {}
            }
        """.trimIndent())
        myFixture.addFileToProject("cake2/app/View/Widget/index.ctp", "<?php echo 1;")
        val result = completeIn("cake2/app/View/Widget/index.ctp", """echo ${'$'}this->Form->create(null, array('url' => array('action' => '<caret>')));""")
        assertSameElements(result!!, "index", "tally")
    }

    fun `test Form create with null in a controller with the default model offers the actions of that model's controller`() {
        myFixture.addFileToProject("cake2/app/Controller/WidgetController.php", """
            <?php
            class WidgetController extends AppController {
                public function index() {}
                public function tally() {}
            }
        """.trimIndent())
        myFixture.addFileToProject("cake2/app/View/Widget/index.ctp", "<?php echo 1;")
        val result = completeIn("cake2/app/View/Widget/index.ctp", """echo ${'$'}this->Form->create(null, array('url' => array('action' => '<caret>')));""")
        assertNoCompletions(result)
    }

    fun `test mapResources offers app controllers and plugin controllers with their plugin`() {
        val result = completeRoutes("""Router::mapResources('<caret>');""")
        assertNotNull(result)
        assertContainsElements(result!!, "articles", "blog_posts", "Probe.articles", "Probe.probe")
    }

    fun `test mapResources in an array offers controllers`() {
        val result = completeRoutes("""Router::mapResources(array('articles', '<caret>'));""")
        assertNotNull(result)
        assertContainsElements(result!!, "articles", "blog_posts")
    }

    fun `test Router redirect offers the controller's actions`() {
        val result = completeRoutes("""Router::redirect('/old', array('controller' => 'blog_posts', 'action' => '<caret>'));""")
        assertSameElements(result!!, "index", "add")
    }

    fun `test an unrelated method's array offers nothing`() {
        val result = completeInArticlesController("""
            public function add() { ${'$'}this->set(array('action' => '<caret>')); }
        """)
        assertNoCompletions(result)
    }

    fun `test controllers outside the app's controller directories are not offered`() {
        myFixture.addFileToProject("cake2/lib/Cake/Test/test_app/Controller/TestsAppsController.php", """
            <?php
            class TestsAppsController extends Controller { public function index() {} }
        """.trimIndent())
        myFixture.addFileToProject("cake2/examples/app/Controller/ExamplesController.php", """
            <?php
            class ExamplesController extends Controller { public function index() {} }
        """.trimIndent())
        val result = completeRoutes("""Router::connect('/x', array('controller' => '<caret>'));""")
        assertNotNull(result)
        assertContainsElements(result!!, "articles")
        assertDoesntContain(result, "tests_apps", "examples")
    }
}
