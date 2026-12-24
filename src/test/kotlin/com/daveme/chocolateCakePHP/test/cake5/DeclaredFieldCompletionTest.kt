package com.daveme.chocolateCakePHP.test.cake5

class DeclaredFieldCompletionTest : Cake5BaseTestCase() {

    // AppController loads its components in initialize(), which rules out the others:
    override val controllerParent = "\\Cake\\Controller\\Controller"

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake5/src5/Controller/Component/MovieMetadataComponent.php",
            "cake5/src5/Controller/Component/UnloadedComponent.php",
        )
    }

    fun `test a component is offered under its name without the suffix`() {
        val result = completionsInController("\$this-><caret>")
        assertTrue(result.contains("MovieMetadata"))
        assertEquals("App\\Controller\\Component\\UnloadedComponent", typeTextOf("Unloaded"))
    }

    fun `test a component the controller declares as a field is offered once`() {
        configure(controller(members = "public \$Unloaded;", body = "\$this-><caret>"))
        val result = completions()
        assertEquals(1, result.count { it == "Unloaded" })
        assertTrue(result.contains("MovieMetadata"))
    }

    fun `test a component an interface of the controller declares is offered once`() {
        writeFile("$controllerDirectory/HasUnloaded.php", """
            <?php
            namespace App\Controller;

            /**
             * @property \App\Controller\Component\UnloadedComponent ${'$'}Unloaded
             */
            interface HasUnloaded
            {
            }
        """.trimIndent())
        configure(writeFile("$controllerDirectory/MovieController.php", """
            <?php
            namespace App\Controller;

            class MovieController extends \Cake\Controller\Controller implements HasUnloaded
            {
                public function index()
                {
                    ${'$'}this-><caret>
                }
            }
        """.trimIndent()))
        val result = completions()
        assertEquals(1, result.count { it == "Unloaded" })
        assertTrue(result.contains("MovieMetadata"))
    }
}
