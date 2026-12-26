package com.daveme.chocolateCakePHP.test.cake4

import com.daveme.chocolateCakePHP.configuredmember.ControllerComponentsGotoDeclarationHandler
import com.jetbrains.php.lang.psi.elements.PhpClass

class ConfiguredNameCompletionTest : Cake4BaseTestCase() {

    override fun setUpTestFiles() {
        listOf(
            "cake4/src4/Controller/AppController.php",
            "cake4/src4/View/AppView.php",
            "cake4/src4/Controller/Component/MovieMetadataComponent.php",
            "cake4/src4/Controller/Component/InsidePluginComponent.php",
            "cake4/src4/Controller/Component/UnloadedComponent.php",
            "cake4/vendor/test/test_plugin/src/Controller/Component/InsidePluginComponent.php",
            "cake4/vendor/test/test_plugin/src/Controller/Component/ConditionalComponent.php",
            "cake4/src4/View/Helper/MovieFormatterHelper.php",
            "cake4/src4/View/Helper/ArtistFormatterHelper.php",
            "cake4/vendor/test/test_plugin/src/View/Helper/SharedHelper.php",
            "cake4/src4/Model/Table/MoviesTable.php",
            "cake4/src4/Model/Table/ArticlesTable.php",
            "cake4/vendor/test/test_plugin/src/Model/Table/RatingsTable.php",
            "cake4/vendor/test/test_plugin/src/Model/Table/Sub/NestedTable.php",
        ).forEach { myFixture.copyFileToProject(it) }
    }

    private fun component(name: String, members: String) =
        sourceClass("Controller/Component/${name}Component", members, "\\Cake\\Controller\\Component")

    private fun table(name: String, members: String) =
        sourceClass("Model/Table/${name}Table", members, "\\Cake\\ORM\\Table")

    private fun view(name: String, members: String) =
        sourceClass("View/${name}View", members, "AppView")

    private fun initialize(body: String) = """
        public function initialize(): void
        {
            $body
        }
    """

    fun `test loadComponent offers the app's, the framework's and the plugin's components`() {
        val result = completionsInController("\$this->loadComponent('<caret>');")
        assertContainsElements(result, "MovieMetadata", "InsidePlugin", "FormProtection",
            "TestPlugin.InsidePlugin", "TestPlugin.Conditional")
        assertDoesntContain(result, "MovieFormatter", "Conditional", "Movies", "Component")
    }

    fun `test a component's type text is its class`() {
        completionsInController("\$this->loadComponent('<caret>');")
        assertEquals("App\\Controller\\Component\\MovieMetadataComponent", typeTextOf("MovieMetadata"))
        assertEquals("TestPlugin\\Controller\\Component\\InsidePluginComponent", typeTextOf("TestPlugin.InsidePlugin"))
    }

    fun `test loadComponent leaves out the components the class already loads`() {
        val result = completionsInController("\$this->loadComponent('<caret>');")
        // AppController loads Flash:
        assertDoesntContain(result, "Flash")
    }

    fun `test the className option leaves nothing out`() {
        val result = completionsInController("\$this->loadComponent('Messages', ['className' => '<caret>']);")
        assertContainsElements(result, "Flash", "MovieMetadata", "TestPlugin.InsidePlugin")
        assertDoesntContain(result, "MovieFormatter")
    }

    fun `test a plugin component inserts whole`() {
        configure(controller(body = "\$this->loadComponent('TestPlugin.Ins<caret>');"))
        insertedCompletion()
        assertTrue(myFixture.editor.document.text.contains("\$this->loadComponent('TestPlugin.InsidePlugin');"))
    }

    fun `test the only candidate is inserted`() {
        configure(controller(body = "\$this->loadComponent('MovieMeta<caret>');"))
        insertedCompletion()
        assertTrue(myFixture.editor.document.text.contains("\$this->loadComponent('MovieMetadata');"))
    }

    fun `test a sub-namespaced component is offered with a slash and resolves`() {
        component("Admin/Audit", "")
        val result = completionsInController("\$this->loadComponent('<caret>');")
        assertContainsElements(result, "Admin/Audit")

        configure(controller(body = "\$this->loadComponent('Admin/Au<caret>dit');"))
        val targets = gotoTargets<ControllerComponentsGotoDeclarationHandler>()
        assertEquals(listOf("\\App\\Controller\\Component\\Admin\\AuditComponent"), targets.map { (it as PhpClass).fqn })
    }

    fun `test the components property of a component leaves out its other entries`() {
        configure(component("Probe", "public \$components = ['MovieMetadata', '<caret>'];"))
        val result = completions()
        assertContainsElements(result, "Unloaded", "Flash")
        assertDoesntContain(result, "MovieMetadata")
    }

    fun `test the className of an entry in the components property`() {
        configure(controller(members = "public \$components = ['Meta' => ['className' => '<caret>']];"))
        assertContainsElements(completions(), "MovieMetadata", "TestPlugin.InsidePlugin")
    }

    fun `test nothing is offered on an alias key`() {
        configure(controller(members = "public \$components = ['Me<caret>ta' => ['className' => 'MovieMetadata']];"))
        assertNoCompletions()
    }

    fun `test the components property of an unrelated class offers nothing`() {
        configure(sourceClass("Lib/Probe", "public \$components = ['<caret>'];"))
        assertNoCompletions()
    }

    fun `test loadComponent outside a controller or a component offers nothing`() {
        configure(table("Probes", initialize("\$this->loadComponent('<caret>');")))
        assertNoCompletions()
    }

    fun `test loadHelper in a view class offers helpers`() {
        configure(view("Probe", initialize("\$this->loadHelper('<caret>');")))
        val result = completions()
        assertContainsElements(result, "MovieFormatter", "Form", "TestPlugin.Shared")
        assertDoesntContain(result, "MovieMetadata")
        // AppView loads Html:
        assertDoesntContain(result, "Html")
    }

    fun `test addHelper in a view class offers helpers`() {
        configure(view("Probe", initialize("\$this->addHelper('<caret>');")))
        assertContainsElements(completions(), "MovieFormatter", "TestPlugin.Shared")
    }

    fun `test the view builder's addHelper offers helpers`() {
        val result = completionsInController("\$this->viewBuilder()->addHelper('<caret>');")
        assertContainsElements(result, "MovieFormatter", "Html")
        assertDoesntContain(result, "MovieMetadata")
    }

    fun `test the view builder's helpers arrays offer helpers`() {
        for (method in listOf("addHelpers", "setHelpers")) {
            val result = completionsInController(
                "\$this->viewBuilder()->setClassName('App')->$method(['ArtistFormatter', '<caret>']);"
            )
            assertContainsElements(result, "MovieFormatter", "Html")
            assertDoesntContain(result, "ArtistFormatter", "MovieMetadata")
        }
    }

    fun `test the view builder's helpers offers nothing, as the builder has no such method`() {
        assertNoCompletionsInController("\$this->viewBuilder()->helpers(['<caret>']);")
    }

    fun `test the className of a view builder helper`() {
        val result = completionsInController(
            "\$this->viewBuilder()->addHelpers(['Fmt' => ['className' => '<caret>']]);"
        )
        assertContainsElements(result, "MovieFormatter", "TestPlugin.Shared")
    }

    fun `test the helpers property of a helper, a controller and a cell offers helpers`() {
        for (file in listOf(
            helper("Probe", "public \$helpers = ['<caret>'];"),
            controller(members = "public \$helpers = ['<caret>'];"),
            cell("Probe", "public \$helpers = ['<caret>'];"),
        )) {
            configure(file)
            assertContainsElements(completions(), "MovieFormatter", "TestPlugin.Shared")
        }
    }

    fun `test the helpers property of a view class offers nothing`() {
        configure(view("Probe", "public \$helpers = ['<caret>'];"))
        assertNoCompletions()
    }

    fun `test an association method offers table aliases`() {
        for (method in listOf("belongsTo", "hasOne", "hasMany", "belongsToMany")) {
            configure(table("Probes", initialize("\$this->$method('<caret>');")))
            val result = completions()
            assertContainsElements(result, "Movies", "Articles", "TestPlugin.Ratings", "TestPlugin.Sub/Nested")
            assertDoesntContain(result, "MovieMetadata", "MovieFormatter")
        }
    }

    fun `test an association method leaves out the associations the table already has`() {
        configure(table("Probes", initialize("\$this->belongsTo('Movies');\n\$this->hasMany('<caret>');")))
        val result = completions()
        assertContainsElements(result, "Articles")
        assertDoesntContain(result, "Movies")
    }

    fun `test the className of an association`() {
        configure(table("Probes", initialize("\$this->belongsTo('Directors', ['className' => '<caret>']);")))
        assertContainsElements(completions(), "Movies", "TestPlugin.Ratings")
    }

    fun `test addAssociations offers table aliases`() {
        configure(table("Probes", initialize(
            "\$this->addAssociations(['belongsTo' => ['Movies', '<caret>']]);"
        )))
        val result = completions()
        assertContainsElements(result, "Articles", "TestPlugin.Ratings")
        assertDoesntContain(result, "Movies")
    }

    fun `test the className of an addAssociations entry`() {
        configure(table("Probes", initialize(
            "\$this->addAssociations(['hasMany' => ['Reviews' => ['className' => '<caret>']]]);"
        )))
        assertContainsElements(completions(), "Movies", "TestPlugin.Ratings")
    }

    fun `test addAssociations resolves for go to declaration`() {
        configure(table("Probes", initialize(
            "\$this->addAssociations(['belongsTo' => ['TestPlugin.Rat<caret>ings']]);"
        )))
        val targets = gotoTargets<ControllerComponentsGotoDeclarationHandler>()
        assertEquals(listOf("\\TestPlugin\\Model\\Table\\RatingsTable"), targets.map { (it as PhpClass).fqn })
    }

    fun `test an association method outside a table offers nothing`() {
        assertNoCompletionsInController("\$this->belongsTo('<caret>');")
    }

    fun `test the strings of other calls offer nothing`() {
        assertNoCompletionsInController("\$this->log('<caret>');")
    }

    fun `test loadModel offers table aliases`() {
        val result = completionsInController("\$this->loadModel('<caret>');")
        assertContainsElements(result, "Movies", "Articles", "TestPlugin.Ratings")
        assertDoesntContain(result, "MovieMetadata")
    }

    fun `test loadModel offers nothing in its second argument`() {
        assertNoCompletionsInController("\$this->loadModel('Movies', '<caret>');")
    }
}
