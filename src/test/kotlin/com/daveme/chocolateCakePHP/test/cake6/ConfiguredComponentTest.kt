package com.daveme.chocolateCakePHP.test.cake6

import com.daveme.chocolateCakePHP.controller.ControllerComponentsGotoDeclarationHandler
import com.daveme.chocolateCakePHP.controller.ControllerFieldGotoDeclarationHandler
import com.jetbrains.php.lang.psi.elements.PhpClass

class ConfiguredComponentTest : Cake6BaseTestCase() {

    override val controllerParent = "ChildConfiguredController"

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake6/src6/Controller/AppController.php",
            "cake6/src6/Controller/ConfiguredController.php",
            "cake6/src6/Controller/ChildConfiguredController.php",
            "cake6/src6/Controller/BeforeFilterOnlyController.php",
            "cake6/src6/Controller/MovieController.php",
            "cake6/src6/Controller/Component/MovieMetadataComponent.php",
            "cake6/src6/Controller/Component/InsidePluginComponent.php",
            "cake6/src6/Controller/Component/ConditionalComponent.php",
            "cake6/src6/Controller/Component/UnloadedComponent.php",
            "cake6/vendor/test/test_plugin/src/Controller/Component/InsidePluginComponent.php",
            "cake6/vendor/test/test_plugin/src/Controller/Component/ConditionalComponent.php",
            "cake6/src6/Model/Table/MoviesTable.php",
            "cake6/src6/Model/Table/ArticlesTable.php",
        )
    }

    private fun configureControllerWithBody(path: String, body: String) {
        configure(fixtureWith(path, "    public function probe()\n    {\n        $body\n    }"))
    }

    private fun configureConfiguredController(body: String) =
        configureControllerWithBody("cake6/src6/Controller/ConfiguredController.php", body)

    private fun completionsOnThis(): List<String> {
        val result = completions()
        return result
    }

    fun `test aliased load with class constant resolves to the class and not by convention`() {
        configureConfiguredController("\$this->Me<caret>ta;")
        assertEquals(
            setOf(
                "\\App\\Controller\\Component\\MovieMetadataComponent",
                // Unioned from the re-load in reload():
                "\\App\\Controller\\Component\\ConditionalComponent",
                "\\TestPlugin\\Controller\\Component\\ConditionalComponent",
            ),
            fieldTypeAtCaret()
        )
    }

    fun `test aliased load with plain class name string is not treated as an FQN`() {
        configureConfiguredController("\$this->Leg<caret>acy;")
        assertEquals(setOf("\\App\\Controller\\Component\\MovieMetadataComponent"), fieldTypeAtCaret())
    }

    fun `test plugin prefixed load resolves to the plugin component only`() {
        configureConfiguredController("\$this->Inside<caret>Plugin;")
        assertEquals(setOf("\\TestPlugin\\Controller\\Component\\InsidePluginComponent"), fieldTypeAtCaret())
    }

    fun `test core component load resolves to the core class`() {
        configureConfiguredController("\$this->Fl<caret>ash;")
        assertEquals(setOf("\\Cake\\Controller\\Component\\FlashComponent"), fieldTypeAtCaret())
    }

    fun `test unloaded table property keeps convention`() {
        configureConfiguredController("\$this->Mov<caret>ies;")
        assertTrue(fieldTypeAtCaret().contains("\\App\\Model\\Table\\MoviesTable"))
    }

    fun `test loads resolve through parent classes`() {
        configure(controller(
            name = "Usage",
            body = """${'$'}this->Leg<caret>acy;""",
        ))
        assertEquals(setOf("\\App\\Controller\\Component\\MovieMetadataComponent"), fieldTypeAtCaret())
    }

    fun `test field declared in a parent class keeps its declared type`() {
        configure(writeFile("FieldInheritingController.php", """
        <?php
        namespace App\Controller;

        class FieldDeclaringController extends AppController
        {
            /** @var \App\Model\Table\MoviesTable */
            public ${'$'}Legacy;
        }

        class FieldInheritingController extends FieldDeclaringController
        {
            public function initialize(): void {
                ${'$'}this->loadComponent('Legacy', ['className' => 'MovieMetadata']);
            }

            public function index() {
                ${'$'}this->Leg<caret>acy;
            }
        }
        """.trimIndent()))
        // ControllerFieldTypeProvider still unions in the configured component:
        assertTrue(fieldTypeAtCaret().contains("\\App\\Model\\Table\\MoviesTable"))
    }

    fun `test flash resolves through the child controller`() {
        configureControllerWithBody("cake6/src6/Controller/ChildConfiguredController.php", "\$this->Fl<caret>ash;")
        assertEquals(setOf("\\Cake\\Controller\\Component\\FlashComponent"), fieldTypeAtCaret())
    }

    fun `test an unloaded table property leaves out the framework's magic types`() {
        configureConfiguredController("\$this->Mov<caret>ies;")
        val types = fieldTypeAtCaret()
        assertTrue(types.contains("\\App\\Model\\Table\\MoviesTable"))
        for (magicType in listOf("\\null", "\\mixed", "\\Cake\\ORM\\Table", "\\Cake\\Controller\\Component")) {
            assertFalse("Unexpected $magicType in $types", types.contains(magicType))
        }
    }

    fun `test a field with no class by convention keeps its native type`() {
        configureConfiguredController("\$this->Nonexist<caret>ent;")
        assertTrue(fieldTypeAtCaret().contains("\\Cake\\ORM\\Table"))
    }

    fun `test a beforeFilter load with no class by convention leaves out the framework's magic types`() {
        configureControllerWithBody("cake6/src6/Controller/BeforeFilterOnlyController.php", "\$this->La<caret>te;")
        val types = fieldTypeAtCaret()
        assertTrue(types.contains("\\App\\Controller\\Component\\MovieMetadataComponent"))
        for (magicType in listOf("\\null", "\\mixed", "\\Cake\\ORM\\Table", "\\Cake\\Controller\\Component")) {
            assertFalse("Unexpected $magicType in $types", types.contains(magicType))
        }
    }

    fun `test load in beforeFilter is unioned with convention`() {
        configureConfiguredController("\$this->Conditional-><caret>")
        val result = completionsOnThis()
        assertTrue(result.contains("pluginConditionalMethod"))
        assertTrue(result.contains("appConditionalMethod"))
    }

    fun `test reload in an action is unioned onto the initialize load`() {
        configureConfiguredController("\$this->Meta-><caret>")
        val result = completionsOnThis()
        assertTrue(result.contains("generateMetadata"))
        assertTrue(result.contains("appConditionalMethod"))
    }

    fun `test completion on a loaded component leaves out table methods`() {
        configureConfiguredController("\$this->Legacy-><caret>")
        val result = completionsOnThis()
        assertTrue(result.contains("generateMetadata"))
        // Controller::__get in the framework is typed as Component|Table:
        assertFalse("Unexpected table method in $result", result.contains("newEntity"))
    }

    fun `test component completion lists only the loaded aliases`() {
        configureConfiguredController("\$this-><caret>")
        val result = completionsOnThis()
        for (alias in listOf("MovieMetadata", "Meta", "Legacy", "InsidePlugin", "Flash", "Conditional", "RequestHandler")) {
            assertTrue("Expected $alias in $result", result.contains(alias))
        }
        assertFalse(result.contains("Unloaded"))
        assertEquals(1, result.count { it == "MovieMetadata" })

        // Nothing in the chain calls loadModel, so tables keep the full list:
        assertTrue(result.contains("Movies"))
        assertTrue(result.contains("Articles"))
    }

    fun `test loaded alias shows the resolved class as type text`() {
        configureConfiguredController("\$this-><caret>")
        completions()
        assertEquals("App\\Controller\\Component\\MovieMetadataComponent", typeTextOf("Legacy"))
    }

    fun `test component completion without loads lists all components`() {
        configureControllerWithBody("cake6/src6/Controller/MovieController.php", "\$this-><caret>")
        val result = completionsOnThis()
        assertTrue(result.contains("Unloaded"))
        assertTrue(result.contains("MovieMetadata"))
        assertTrue(result.contains("Flash"))
    }

    fun `test component completion with only a beforeFilter load lists the alias and convention`() {
        configureControllerWithBody("cake6/src6/Controller/BeforeFilterOnlyController.php", "\$this-><caret>")
        val result = completionsOnThis()
        assertTrue(result.contains("Late"))
        assertTrue(result.contains("Unloaded"))
    }

    fun `test goto declaration on an aliased field has one target`() {
        configureConfiguredController("\$this->Leg<caret>acy;")
        val targets = gotoDeclarationHandlerTargets(ControllerFieldGotoDeclarationHandler())
        assertNotNull(targets)
        assertEquals(listOf("MovieMetadataComponent"), targets!!.map { (it as PhpClass).name })
    }

    fun `test goto declaration on a plugin prefixed field has one target`() {
        configureConfiguredController("\$this->Inside<caret>Plugin;")
        val targets = gotoDeclarationHandlerTargets(ControllerFieldGotoDeclarationHandler())
        assertNotNull(targets)
        assertEquals(listOf("\\TestPlugin\\Controller\\Component\\InsidePluginComponent"),
            targets!!.map { (it as PhpClass).fqn })
    }

    fun `test goto declaration on the loadComponent string`() {
        configure(writeFile("StringController.php", """
        <?php
        namespace App\Controller;

        class StringController extends AppController
        {
            public function initialize(): void {
                ${'$'}this->loadComponent('MovieMeta<caret>data');
            }
        }
        """.trimIndent()))
        val targets = gotoDeclarationHandlerTargets(ControllerComponentsGotoDeclarationHandler())
        assertNotNull(targets)
        assertEquals(listOf("MovieMetadataComponent"), targets!!.map { (it as PhpClass).name })
    }

    fun `test goto declaration on a plugin prefixed loadComponent string`() {
        configure(writeFile("StringController.php", """
        <?php
        namespace App\Controller;

        class StringController extends AppController
        {
            public function initialize(): void {
                ${'$'}this->loadComponent('TestPlugin.Inside<caret>Plugin');
            }
        }
        """.trimIndent()))
        val targets = gotoDeclarationHandlerTargets(ControllerComponentsGotoDeclarationHandler())
        assertNotNull(targets)
        assertEquals(listOf("\\TestPlugin\\Controller\\Component\\InsidePluginComponent"),
            targets!!.map { (it as PhpClass).fqn })
    }

    fun `test goto declaration on the alias and className strings`() {
        configure(writeFile("StringController.php", """
        <?php
        namespace App\Controller;

        class StringController extends AppController
        {
            public function initialize(): void {
                ${'$'}this->loadComponent('Al<caret>ias', ['className' => 'TestPlugin.Conditional']);
            }
        }
        """.trimIndent()))
        val aliasTargets = gotoDeclarationHandlerTargets(ControllerComponentsGotoDeclarationHandler())
        assertEquals(listOf("\\TestPlugin\\Controller\\Component\\ConditionalComponent"),
            aliasTargets!!.map { (it as PhpClass).fqn })

        val offset = myFixture.file.text.indexOf("Conditional'")
        myFixture.editor.caretModel.moveToOffset(offset + 2)
        val classNameTargets = gotoDeclarationHandlerTargets(ControllerComponentsGotoDeclarationHandler())
        assertEquals(listOf("\\TestPlugin\\Controller\\Component\\ConditionalComponent"),
            classNameTargets!!.map { (it as PhpClass).fqn })
    }

    private fun configureDeclaringComponent(components: String) {
        configure(sourceClass(
            "Controller/Component/DeclaringComponent",
            "protected array \$components = $components;",
            parent = "\\Cake\\Controller\\Component"
        ))
    }

    private fun declarationTargets(): List<String> =
        gotoDeclarationHandlerTargets(ControllerComponentsGotoDeclarationHandler()).orEmpty()
            .map { (it as PhpClass).fqn }

    fun `test goto declaration on a components property string in a component`() {
        configureDeclaringComponent("['MovieMeta<caret>data', 'Unloaded']")
        assertEquals(listOf("\\App\\Controller\\Component\\MovieMetadataComponent"), declarationTargets())
    }

    fun `test goto declaration on a plugin prefixed components property string in a component`() {
        configureDeclaringComponent("['TestPlugin.Inside<caret>Plugin']")
        assertEquals(listOf("\\TestPlugin\\Controller\\Component\\InsidePluginComponent"), declarationTargets())
    }

    fun `test goto declaration on the alias and className strings of a components property in a component`() {
        configureDeclaringComponent("['Al<caret>ias' => ['className' => 'MovieMetadata']]")
        assertEquals(listOf("\\App\\Controller\\Component\\MovieMetadataComponent"), declarationTargets())

        configureDeclaringComponent("['Alias' => ['className' => 'MovieMeta<caret>data']]")
        assertEquals(listOf("\\App\\Controller\\Component\\MovieMetadataComponent"), declarationTargets())
    }

    private fun configureUnionReceiver(body: String) {
        configure(writeFile("UnionController.php", """
        <?php
        namespace App\Controller;

        class UnionController extends \Cake\Controller\Controller
        {
            /**
             * @param ConfiguredController|MovieController ${'$'}c
             */
            public function index(${'$'}c) {
                $body
            }
        }
        """.trimIndent()))
    }

    fun `test union receiver resolves each controller against its own loads`() {
        configureUnionReceiver("\$c->Leg<caret>acy;")
        val types = fieldTypeAtCaret()
        assertTrue(types.contains("\\App\\Controller\\Component\\MovieMetadataComponent"))
        // MovieController does not load Legacy, so it keeps the convention candidates:
        assertTrue(types.contains("\\App\\Controller\\Component\\LegacyComponent"))
    }

    fun `test union receiver keeps convention completion when one controller has no loads`() {
        configureUnionReceiver("\$c-><caret>")
        val result = completionsOnThis()
        assertTrue(result.contains("Legacy"))
        assertTrue(result.contains("Unloaded"))
    }

    fun `test goto declaration on an interpolated loadComponent string gives no targets`() {
        configure(writeFile("StringController.php", """
        <?php
        namespace App\Controller;

        class StringController extends AppController
        {
            public function initialize(): void {
                ${'$'}this->loadComponent("MovieMeta<caret>data${'$'}x");
            }
        }
        """.trimIndent()))
        assertNoGotoTargets<ControllerComponentsGotoDeclarationHandler>()
    }
}
