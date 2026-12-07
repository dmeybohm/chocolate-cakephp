package com.daveme.chocolateCakePHP.test.cake6

import com.daveme.chocolateCakePHP.controller.ControllerComponentsGotoDeclarationHandler
import com.daveme.chocolateCakePHP.view.ViewHelperGotoDeclarationHandler
import com.jetbrains.php.lang.psi.elements.PhpClass

class ConfiguredHelperTest : Cake6BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake6/src6/View/ConfiguredView.php",
            "cake6/configured_view/AppView.php",
            "cake6/src6/View/Helper/ConfiguredHelper.php",
            "cake6/src6/View/Helper/MovieFormatterHelper.php",
            "cake6/src6/View/Helper/ArtistFormatterHelper.php",
            "cake6/src6/View/Helper/SharedHelper.php",
            "cake6/vendor/test/test_plugin/src/View/Helper/SharedHelper.php",
        )
    }

    private fun configureTemplate(body: String) {
        configure(writeFile("cake6/templates/Movie/artist.php", "<?php\n$body\n"))
    }

    private fun configureConfiguredHelper(body: String) {
        configure(writeFile("cake6/src6/View/Helper/ConfiguredHelper.php", """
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

    private fun configureDeclaringHelper(helpers: String) {
        configure(sourceClass(
            "View/Helper/DeclaringHelper",
            "protected array \$helpers = $helpers;",
            parent = "\\Cake\\View\\Helper"
        ))
    }

    private fun declarationTargets(): List<String> =
        gotoDeclarationHandlerTargets(ControllerComponentsGotoDeclarationHandler()).orEmpty()
            .map { (it as PhpClass).fqn }

    fun `test goto declaration on a helpers property string in a helper`() {
        configureDeclaringHelper("['MovieForm<caret>atter', 'ArtistFormatter']")
        assertEquals(listOf("\\App\\View\\Helper\\MovieFormatterHelper"), declarationTargets())
    }

    fun `test goto declaration on a plugin prefixed helpers property string in a helper`() {
        configureDeclaringHelper("['TestPlugin.Sha<caret>red']")
        assertEquals(listOf("\\TestPlugin\\View\\Helper\\SharedHelper"), declarationTargets())
    }

    fun `test goto declaration on the alias and className strings of a helpers property in a helper`() {
        configureDeclaringHelper("['Al<caret>ias' => ['className' => 'ArtistFormatter']]")
        assertEquals(listOf("\\App\\View\\Helper\\ArtistFormatterHelper"), declarationTargets())

        configureDeclaringHelper("['Alias' => ['className' => 'ArtistForm<caret>atter']]")
        assertEquals(listOf("\\App\\View\\Helper\\ArtistFormatterHelper"), declarationTargets())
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
