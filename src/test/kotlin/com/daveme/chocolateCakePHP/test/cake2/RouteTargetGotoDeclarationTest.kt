package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.routing.RouteTargetGotoDeclarationHandler
import com.daveme.chocolateCakePHP.test.configureByFilePathAndText
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.PhpClass

class RouteTargetGotoDeclarationTest : Cake2BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake2/app/Config/core.php",
            "cake2/app/Controller/AppController.php",
            "cake2/app/Controller/ArticlesController.php",
            "cake2/app/Controller/BlogPostsController.php",
            "cake2/app/Plugin/Probe/Controller/ProbeAppController.php",
            "cake2/app/Plugin/Probe/Controller/ArticlesController.php",
            "cake2/app/Plugin/Probe/Controller/ProbeController.php",
            "cake2/app/View/Articles/index.ctp",
        )
    }

    private fun configureRoutes(body: String) {
        myFixture.configureByFilePathAndText("cake2/app/Config/routes.php", "<?php\n$body")
    }

    private fun configureArticlesController(body: String) {
        myFixture.configureByFilePathAndText("cake2/app/Controller/ArticlesController.php", """
            <?php
            class ArticlesController extends AppController {
                public function index() {}
                public function admin_index() {}
                public function admin_edit(${'$'}id) {}
                $body
            }
        """.trimIndent())
    }

    // Class name and directory, since an app and a plugin controller share a name:
    private fun classTargets(): List<Pair<String, String?>> =
        gotoTargets<RouteTargetGotoDeclarationHandler>().filterIsInstance<PhpClass>().map { it.name to it.containingFile?.virtualFile?.parent?.parent?.name }

    private fun methodTargets(): List<Pair<String?, String>> =
        gotoTargets<RouteTargetGotoDeclarationHandler>().filterIsInstance<Method>().map {
            "${it.containingFile?.virtualFile?.parent?.parent?.name}/${it.containingClass?.name}" to it.name
        }

    fun `test underscored controller key goes to the app's class`() {
        configureRoutes("""Router::connect('/x', array('controller' => 'blog_po<caret>sts'));""")
        assertEquals(listOf("BlogPostsController" to "app"), classTargets())
    }

    fun `test camel cased controller key goes to the app's class`() {
        configureRoutes("""Router::connect('/x', array('controller' => 'BlogPo<caret>sts'));""")
        assertEquals(listOf("BlogPostsController" to "app"), classTargets())
    }

    fun `test plugin key picks the plugin's class of a shared name`() {
        configureRoutes("""Router::connect('/x', array('plugin' => 'probe', 'controller' => 'arti<caret>cles'));""")
        assertEquals(listOf("ArticlesController" to "Probe"), classTargets())
    }

    fun `test no plugin key picks the app's class of a shared name`() {
        configureRoutes("""Router::connect('/x', array('controller' => 'arti<caret>cles'));""")
        assertEquals(listOf("ArticlesController" to "app"), classTargets())
    }

    fun `test action key goes to the method`() {
        configureRoutes("""Router::connect('/x', array('controller' => 'articles', 'action' => 'view_a<caret>ll'));""")
        assertEquals(listOf("app/ArticlesController" to "view_all"), methodTargets())
    }

    fun `test action key in another case goes to the method`() {
        configureRoutes("""Router::connect('/x', array('controller' => 'articles', 'action' => 'VIE<caret>W'));""")
        assertEquals(listOf("app/ArticlesController" to "view"), methodTargets())
    }

    fun `test action key with the admin flag goes to the prefixed method`() {
        configureRoutes("""Router::connect('/x', array('admin' => true, 'controller' => 'articles', 'action' => 'ed<caret>it'));""")
        assertEquals(listOf("app/ArticlesController" to "admin_edit"), methodTargets())
    }

    fun `test a prefixed action without a prefix goes nowhere`() {
        configureRoutes("""Router::connect('/x', array('controller' => 'articles', 'action' => 'admin_in<caret>dex'));""")
        assertEmpty(gotoTargets<RouteTargetGotoDeclarationHandler>())
    }

    fun `test plugin key alone goes nowhere but resolves the action in the plugin's controller`() {
        configureRoutes("""Router::connect('/x', array('plugin' => 'pro<caret>be', 'action' => 'status'));""")
        assertEmpty(gotoTargets<RouteTargetGotoDeclarationHandler>())
        configureRoutes("""Router::connect('/x', array('plugin' => 'probe', 'action' => 'sta<caret>tus'));""")
        assertEquals(listOf("Probe/ProbeController" to "status"), methodTargets())
    }

    fun `test prefix key goes nowhere`() {
        configureRoutes("""Router::connect('/x', array('prefix' => 'ad<caret>min', 'controller' => 'articles'));""")
        assertEmpty(gotoTargets<RouteTargetGotoDeclarationHandler>())
    }

    fun `test action key with no controller in an admin method goes to the prefixed method`() {
        configureArticlesController("""public function admin_add() { ${'$'}this->redirect(array('action' => 'ed<caret>it')); }""")
        assertEquals(listOf("app/ArticlesController" to "admin_edit"), methodTargets())
    }

    fun `test action key written with the prefix in an admin method goes to the prefixed method`() {
        configureArticlesController("""public function admin_add() { ${'$'}this->redirect(array('action' => 'admin_ed<caret>it')); }""")
        assertEquals(listOf("app/ArticlesController" to "admin_edit"), methodTargets())
    }

    fun `test controller key in a view file goes to the class of the rendering controller's plugin`() {
        myFixture.configureByFilePathAndText("cake2/app/View/Articles/index.ctp", """
            <?php echo ${'$'}this->Html->link('x', array('controller' => 'arti<caret>cles', 'action' => 'index'));
        """.trimIndent())
        assertEquals(listOf("ArticlesController" to "app"), classTargets())
    }

    fun `test Form create with a model goes to the action of the model's controller`() {
        myFixture.configureByFilePathAndText("cake2/app/View/Articles/index.ctp", """
            <?php echo ${'$'}this->Form->create('BlogPost', array('url' => array('action' => 'a<caret>dd')));
        """.trimIndent())
        assertEquals(listOf("app/BlogPostsController" to "add"), methodTargets())
    }

    fun `test mapResources goes to the controller`() {
        configureRoutes("""Router::mapResources(array('blog_po<caret>sts'));""")
        assertEquals(listOf("BlogPostsController" to "app"), classTargets())
    }

    fun `test mapResources with a plugin goes to the plugin's controller`() {
        configureRoutes("""Router::mapResources('Probe.arti<caret>cles');""")
        assertEquals(listOf("ArticlesController" to "Probe"), classTargets())
    }

    fun `test Router redirect goes to the action`() {
        configureRoutes("""Router::redirect('/old', array('controller' => 'blog_posts', 'action' => 'a<caret>dd'));""")
        assertEquals(listOf("app/BlogPostsController" to "add"), methodTargets())
    }
}
