package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.configuredmember.ControllerComponentsGotoDeclarationHandler
import com.daveme.chocolateCakePHP.viewhelper.ViewHelperGotoDeclarationHandler
import com.jetbrains.php.lang.psi.elements.PhpClass

class ConfiguredHelperTest : Cake5BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake5/src5/View/ConfiguredView.php",
            "cake5/configured_view/AppView.php",
            "cake5/src5/View/Helper/ConfiguredHelper.php",
            "cake5/src5/View/Helper/MovieFormatterHelper.php",
            "cake5/src5/View/Helper/ArtistFormatterHelper.php",
            "cake5/src5/View/Helper/SharedHelper.php",
            "cake5/vendor/test/test_plugin/src/View/Helper/SharedHelper.php",
        )
    }

    private fun configureTemplate(body: String) {
        configure(writeFile("cake5/templates/Movie/artist.php", "<?php\n$body\n"))
    }

    private fun configureConfiguredHelper(body: String) {
        configure(writeFile("cake5/src5/View/Helper/ConfiguredHelper.php", """
        <?php

        namespace App\View\Helper;

        class ConfiguredHelper extends \Cake\View\Helper
        {
            protected array ${'$'}helpers = ['MovieFormatter', 'Alias' => ['className' => 'ArtistFormatter']];

            public function probe() {
                $body
            }
        }
        """.trimIndent()))
    }

    fun `test aliased helper in a template resolves through the view`() {
        configureTemplate("\$this->Fm<caret>t;")
        assertEquals(setOf("\\App\\View\\Helper\\MovieFormatterHelper"), fieldTypeAtCaret())
    }

    fun `test plugin prefixed helper in a template resolves to the plugin helper only`() {
        configureTemplate("\$this->Sha<caret>red;")
        assertEquals(setOf("\\TestPlugin\\View\\Helper\\SharedHelper"), fieldTypeAtCaret())
    }

    fun `test helper the view does not load keeps convention in a template`() {
        configureTemplate("\$this->ArtistForm<caret>atter;")
        assertTrue(fieldTypeAtCaret().contains("\\App\\View\\Helper\\ArtistFormatterHelper"))
    }

    fun `test helper the view does not load leaves out the framework's magic types`() {
        configureTemplate("\$this->ArtistForm<caret>atter;")
        val types = fieldTypeAtCaret()
        assertTrue(types.contains("\\App\\View\\Helper\\ArtistFormatterHelper"))
        for (magicType in listOf("\\null", "\\Cake\\View\\Helper")) {
            assertFalse("Unexpected $magicType in $types", types.contains(magicType))
        }
    }

    fun `test aliased helper in a helper resolves through the helpers array`() {
        configureConfiguredHelper("\$this->Ali<caret>as;")
        assertEquals(setOf("\\App\\View\\Helper\\ArtistFormatterHelper"), fieldTypeAtCaret())
    }

    fun `test plain helper in a helper resolves by name`() {
        configureConfiguredHelper("\$this->MovieForm<caret>atter;")
        assertEquals(setOf("\\App\\View\\Helper\\MovieFormatterHelper"), fieldTypeAtCaret())
    }

    fun `test helper completion in a template lists the loaded aliases first and keeps convention`() {
        configureTemplate("\$this-><caret>")
        val result = completions()
        for (alias in listOf("Html", "Fmt", "Shared", "ArtistFormatter")) {
            assertTrue("Expected $alias in $result", result.contains(alias))
        }
        assertEquals(1, result.count { it == "Shared" })

        assertEquals("App\\View\\Helper\\MovieFormatterHelper", typeTextOf("Fmt"))
    }

    fun `test helper completion in a helper lists only the helpers array`() {
        configureConfiguredHelper("return \$this-><caret>;")
        val result = completions()
        assertTrue(result.contains("MovieFormatter"))
        assertTrue(result.contains("Alias"))
        assertFalse(result.contains("Shared"))
        assertFalse(result.contains("ArtistFormatter"))
    }

    fun `test goto declaration on an aliased helper in a template`() {
        configureTemplate("\$this->Fm<caret>t;")
        val targets = gotoDeclarationHandlerTargets(ViewHelperGotoDeclarationHandler())
        assertNotNull(targets)
        assertEquals(listOf("\\App\\View\\Helper\\MovieFormatterHelper"), targets!!.map { (it as PhpClass).fqn })
    }

    fun `test goto declaration on an aliased helper in a helper`() {
        configureConfiguredHelper("\$this->Ali<caret>as;")
        val targets = gotoDeclarationHandlerTargets(ViewHelperGotoDeclarationHandler())
        assertNotNull(targets)
        assertEquals(listOf("\\App\\View\\Helper\\ArtistFormatterHelper"), targets!!.map { (it as PhpClass).fqn })
    }

    fun `test goto declaration on a helpers property string in a helper`() {
        configure(helper("Declaring", "protected array \$helpers = ['MovieForm<caret>atter', 'ArtistFormatter'];"))
        assertEquals(listOf("\\App\\View\\Helper\\MovieFormatterHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())
    }

    fun `test goto declaration on a plugin prefixed helpers property string in a helper`() {
        configure(helper("Declaring", "protected array \$helpers = ['TestPlugin.Sha<caret>red'];"))
        assertEquals(listOf("\\TestPlugin\\View\\Helper\\SharedHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())
    }

    fun `test goto declaration on the alias and className strings of a helpers property in a helper`() {
        configure(helper("Declaring", "protected array \$helpers = ['Al<caret>ias' => ['className' => 'ArtistFormatter']];"))
        assertEquals(listOf("\\App\\View\\Helper\\ArtistFormatterHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())

        configure(helper("Declaring", "protected array \$helpers = ['Alias' => ['className' => 'ArtistForm<caret>atter']];"))
        assertEquals(listOf("\\App\\View\\Helper\\ArtistFormatterHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())
    }

    fun `test goto declaration on an alias named after another helper goes to its className only`() {
        configure(helper("Declaring", "protected array \$helpers = ['MovieForm<caret>atter' => ['className' => 'ArtistFormatter']];"))
        assertEquals(listOf("\\App\\View\\Helper\\ArtistFormatterHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())
    }

    fun `test an alias named after another helper resolves to its className only in a helper`() {
        configure(helper("Declaring", """
            protected array ${'$'}helpers = ['MovieFormatter' => ['className' => 'ArtistFormatter']];

            public function probe() {
                ${'$'}this->MovieForm<caret>atter;
            }
        """))
        assertEquals(setOf("\\App\\View\\Helper\\ArtistFormatterHelper"), fieldTypeAtCaret())
        val targets = gotoDeclarationHandlerTargets(ViewHelperGotoDeclarationHandler())
        assertEquals(listOf("\\App\\View\\Helper\\ArtistFormatterHelper"), targets!!.map { (it as PhpClass).fqn })
    }

    fun `test goto declaration on an alias with a plugin prefixed className`() {
        configure(helper("Declaring", "protected array \$helpers = ['Al<caret>ias' => ['className' => 'TestPlugin.Shared']];"))
        assertEquals(listOf("\\TestPlugin\\View\\Helper\\SharedHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())

        configure(helper("Declaring", "protected array \$helpers = ['Alias' => ['className' => 'TestPlugin.Sha<caret>red']];"))
        assertEquals(listOf("\\TestPlugin\\View\\Helper\\SharedHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())
    }

    fun `test goto declaration on an alias with a class constant className`() {
        configure(helper("Declaring", "protected array \$helpers = ['Al<caret>ias' => ['className' => ArtistFormatterHelper::class]];"))
        assertEquals(listOf("\\App\\View\\Helper\\ArtistFormatterHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())
    }

    fun `test goto declaration on the alias and className strings of a loadHelper call`() {
        configure(sourceClass(
            "View/LoadingView",
            "public function initialize(): void { \$this->loadHelper('Fm<caret>t', ['className' => 'MovieFormatter']); }",
            parent = "\\Cake\\View\\View"
        ))
        assertEquals(listOf("\\App\\View\\Helper\\MovieFormatterHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())

        configure(sourceClass(
            "View/LoadingView",
            "public function initialize(): void { \$this->loadHelper('Fmt', ['className' => 'MovieForm<caret>atter']); }",
            parent = "\\Cake\\View\\View"
        ))
        assertEquals(listOf("\\App\\View\\Helper\\MovieFormatterHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())
    }

    private fun configureViewBuilderCall(call: String) {
        configure(controller(body = "\$this->viewBuilder()->$call;", parent = "\\Cake\\Controller\\Controller"))
    }

    fun `test goto declaration on the alias and className strings of a view builder addHelper call`() {
        configureViewBuilderCall("addHelper('Fm<caret>t', ['className' => 'MovieFormatter'])")
        assertEquals(listOf("\\App\\View\\Helper\\MovieFormatterHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())

        configureViewBuilderCall("addHelper('Fmt', ['className' => 'MovieForm<caret>atter'])")
        assertEquals(listOf("\\App\\View\\Helper\\MovieFormatterHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())
    }

    fun `test goto declaration on a view builder addHelper call later in a chain`() {
        configureViewBuilderCall("setLayout('wide')->addHelper('TestPlugin.Sha<caret>red')")
        assertEquals(listOf("\\TestPlugin\\View\\Helper\\SharedHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())
    }

    fun `test goto declaration on the strings of a view builder helpers array`() {
        configureViewBuilderCall("addHelpers(['MovieForm<caret>atter', 'Fmt' => ['className' => 'ArtistFormatter']])")
        assertEquals(listOf("\\App\\View\\Helper\\MovieFormatterHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())

        configureViewBuilderCall("addHelpers(['MovieFormatter', 'Fm<caret>t' => ['className' => 'ArtistFormatter']])")
        assertEquals(listOf("\\App\\View\\Helper\\ArtistFormatterHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())

        configureViewBuilderCall("setHelpers(['Fmt' => ['className' => 'ArtistForm<caret>atter']])")
        assertEquals(listOf("\\App\\View\\Helper\\ArtistFormatterHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())
    }

    fun `test goto declaration ignores the strings of other view builder calls`() {
        configureViewBuilderCall("setLayout('MovieForm<caret>atter')")
        assertEquals(emptyList<String>(), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())

        configureViewBuilderCall("setOptions(['MovieForm<caret>atter'])")
        assertEquals(emptyList<String>(), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())
    }

    fun `test goto declaration ignores an addHelper call that is not on the view builder`() {
        configure(controller(
            body = "\$this->getRequest()->addHelper('MovieForm<caret>atter');",
            parent = "\\Cake\\Controller\\Controller"
        ))
        assertEquals(emptyList<String>(), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())
    }

    fun `test union receiver resolves each helper against its own helpers array`() {
        configure(writeFile("UnionHelper.php", """
        <?php
        namespace App\View\Helper;

        class UnionHelper extends \Cake\View\Helper
        {
            /**
             * @param ConfiguredHelper|MovieFormatterHelper ${'$'}h
             */
            public function probe(${'$'}h) {
                ${'$'}h->Ali<caret>as;
            }
        }
        """.trimIndent()))
        val types = fieldTypeAtCaret()
        assertTrue(types.contains("\\App\\View\\Helper\\ArtistFormatterHelper"))
        // MovieFormatterHelper does not load Alias, so it keeps the convention candidates:
        assertTrue(types.contains("\\App\\View\\Helper\\AliasHelper"))
    }
}
