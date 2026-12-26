package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.configuredmember.ControllerComponentsGotoDeclarationHandler
import com.daveme.chocolateCakePHP.viewhelper.ViewHelperGotoDeclarationHandler
import com.jetbrains.php.lang.psi.elements.PhpClass

class ConfiguredHelperTest : Cake3BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake3/src/View/ConfiguredView.php",
            "cake3/configured_view/AppView.php",
            "cake3/src/View/Helper/ConfiguredHelper.php",
            "cake3/src/View/Helper/MovieFormatterHelper.php",
            "cake3/src/View/Helper/ArtistFormatterHelper.php",
            "cake3/src/View/Helper/SharedHelper.php",
            "cake3/vendor/test/test_plugin/src/View/Helper/SharedHelper.php",
        )
    }

    private fun configureTemplate(body: String) {
        configure(writeFile("cake3/src/Template/Movie/artist.ctp", "<?php\n$body\n"))
    }

    private fun configureConfiguredHelper(body: String) {
        configure(writeFile("cake3/src/View/Helper/ConfiguredHelper.php", """
        <?php

        namespace App\View\Helper;

        class ConfiguredHelper extends \Cake\View\Helper
        {
            public ${'$'}helpers = ['MovieFormatter', 'Alias' => ['className' => 'ArtistFormatter']];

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
        configure(helper("Declaring", "public \$helpers = ['MovieForm<caret>atter', 'ArtistFormatter'];"))
        assertEquals(listOf("\\App\\View\\Helper\\MovieFormatterHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())
    }

    fun `test goto declaration on a plugin prefixed helpers property string in a helper`() {
        configure(helper("Declaring", "public \$helpers = ['TestPlugin.Sha<caret>red'];"))
        assertEquals(listOf("\\TestPlugin\\View\\Helper\\SharedHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())
    }

    fun `test goto declaration on the alias and className strings of a helpers property in a helper`() {
        configure(helper("Declaring", "public \$helpers = ['Al<caret>ias' => ['className' => 'ArtistFormatter']];"))
        assertEquals(listOf("\\App\\View\\Helper\\ArtistFormatterHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())

        configure(helper("Declaring", "public \$helpers = ['Alias' => ['className' => 'ArtistForm<caret>atter']];"))
        assertEquals(listOf("\\App\\View\\Helper\\ArtistFormatterHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())
    }

    fun `test goto declaration on an alias named after another helper goes to its className only`() {
        configure(helper("Declaring", "public \$helpers = ['MovieForm<caret>atter' => ['className' => 'ArtistFormatter']];"))
        assertEquals(listOf("\\App\\View\\Helper\\ArtistFormatterHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())
    }

    fun `test an alias named after another helper resolves to its className only in a helper`() {
        configure(helper("Declaring", """
            public ${'$'}helpers = ['MovieFormatter' => ['className' => 'ArtistFormatter']];

            public function probe() {
                ${'$'}this->MovieForm<caret>atter;
            }
        """))
        assertEquals(setOf("\\App\\View\\Helper\\ArtistFormatterHelper"), fieldTypeAtCaret())
        val targets = gotoDeclarationHandlerTargets(ViewHelperGotoDeclarationHandler())
        assertEquals(listOf("\\App\\View\\Helper\\ArtistFormatterHelper"), targets!!.map { (it as PhpClass).fqn })
    }

    fun `test goto declaration on an alias with a plugin prefixed className`() {
        configure(helper("Declaring", "public \$helpers = ['Al<caret>ias' => ['className' => 'TestPlugin.Shared']];"))
        assertEquals(listOf("\\TestPlugin\\View\\Helper\\SharedHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())

        configure(helper("Declaring", "public \$helpers = ['Alias' => ['className' => 'TestPlugin.Sha<caret>red']];"))
        assertEquals(listOf("\\TestPlugin\\View\\Helper\\SharedHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())
    }

    fun `test goto declaration on an alias with a class constant className`() {
        configure(helper("Declaring", "public \$helpers = ['Al<caret>ias' => ['className' => ArtistFormatterHelper::class]];"))
        assertEquals(listOf("\\App\\View\\Helper\\ArtistFormatterHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())
    }

    fun `test goto declaration on the alias and className strings of a loadHelper call`() {
        configure(sourceClass(
            "View/LoadingView",
            "public function initialize() { \$this->loadHelper('Fm<caret>t', ['className' => 'MovieFormatter']); }",
            parent = "\\Cake\\View\\View"
        ))
        assertEquals(listOf("\\App\\View\\Helper\\MovieFormatterHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())

        configure(sourceClass(
            "View/LoadingView",
            "public function initialize() { \$this->loadHelper('Fmt', ['className' => 'MovieForm<caret>atter']); }",
            parent = "\\Cake\\View\\View"
        ))
        assertEquals(listOf("\\App\\View\\Helper\\MovieFormatterHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())
    }

    private fun configureViewBuilderCall(call: String) {
        configure(controller(body = "\$this->viewBuilder()->$call;", parent = "\\Cake\\Controller\\Controller"))
    }

    fun `test goto declaration on the strings of a view builder helpers array`() {
        configureViewBuilderCall("setHelpers(['MovieForm<caret>atter', 'Fmt' => ['className' => 'ArtistFormatter']])")
        assertEquals(listOf("\\App\\View\\Helper\\MovieFormatterHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())

        configureViewBuilderCall("setHelpers(['MovieFormatter', 'Fm<caret>t' => ['className' => 'ArtistFormatter']])")
        assertEquals(listOf("\\App\\View\\Helper\\ArtistFormatterHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())

        configureViewBuilderCall("helpers(['Fmt' => ['className' => 'ArtistForm<caret>atter']])")
        assertEquals(listOf("\\App\\View\\Helper\\ArtistFormatterHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())
    }

    fun `test goto declaration on a view builder helpers array later in a chain`() {
        configureViewBuilderCall("setLayout('wide')->setHelpers(['TestPlugin.Sha<caret>red'])")
        assertEquals(listOf("\\TestPlugin\\View\\Helper\\SharedHelper"), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())
    }

    fun `test goto declaration ignores the strings of other view builder calls`() {
        configureViewBuilderCall("setLayout('MovieForm<caret>atter')")
        assertEquals(emptyList<String>(), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())

        configureViewBuilderCall("setOptions(['MovieForm<caret>atter'])")
        assertEquals(emptyList<String>(), gotoClassNames<ControllerComponentsGotoDeclarationHandler>())
    }

    fun `test goto declaration ignores a helpers array that is not on the view builder`() {
        configure(controller(
            body = "\$this->getRequest()->setHelpers(['MovieForm<caret>atter']);",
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
