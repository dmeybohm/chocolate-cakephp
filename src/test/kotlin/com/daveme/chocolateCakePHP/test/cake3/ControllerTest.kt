package com.daveme.chocolateCakePHP.test.cake3


class ControllerTest : Cake3BaseTestCase() {

    override val controllerParent = "Controller"

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake3/src/Controller/AppController.php",
            "cake3/src/Controller/Component/MovieMetadataComponent.php",
            "cake3/plugins/Controller/Component/InsidePluginComponent.php",
            "cake3/src/View/AppView.php"
        )
    }

    fun `test completing a component inside a controller`() {
        configure(controller(
            action = "artist", uses = listOf("Cake\\Controller\\Controller"),
            body = """${'$'}metadata = ${'$'}this-><caret>""",
        ))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertNotEmpty(result)
        assertTrue(result!!.contains("MovieMetadata"))
    }

    fun `test completing component methods inside a controller`() {
        configure(controller(
            action = "artist", uses = listOf("Cake\\Controller\\Controller"),
            body = """${'$'}metadata = ${'$'}this->MovieMetadata-><caret>""",
        ))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertNotEmpty(result)
        assertTrue(result!!.contains("generateMetadata"))
    }

    fun `test completing a component from a plugin`() {
        configure(controller(
            action = "artist", uses = listOf("Cake\\Controller\\Controller"),
            body = """${'$'}metadata = ${'$'}this->InsidePlugin-><caret>""",
        ))

        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertNotEmpty(result)
        assertTrue(result!!.contains("insidePluginComponentMethod"))
    }


    fun `test methods on a component are not magically auto-completed for ViewBuilder`() {

        configure(writeFile("cake3/src/Controller/MovieController.php", """
        <?php
        namespace App\Controller;

        class MovieController extends \Cake\Controller\Controller
        {
            public function testViewBuilder() 
            {
                ${'$'}this->viewBuilder()-><caret>
            }
        }
        """.trimIndent()))
        myFixture.completeBasic()

        val result = myFixture.lookupElementStrings
        assertFalse(result!!.contains("MovieMetadata"))
    }

    fun `test nested model completion contributor in cake3 only if parent is a model`() {
        configure(writeFile("cake3/src/Controller/MovieController.php", """
        <?php
        namespace App\Controller;
        
        class MovieController extends \Cake\Controller\Controller
        {
            public function testNestedCake3Model() 
            {
                ${'$'}this->MovieMetadata-><caret>
            }
        }
        """.trimIndent()))
        myFixture.completeBasic()

        val result = myFixture.lookupElementStrings
        assertFalse(result!!.isEmpty())
        assertFalse(result.contains("Director"))
        assertFalse(result.contains("MovieMetadata"))
    }

}